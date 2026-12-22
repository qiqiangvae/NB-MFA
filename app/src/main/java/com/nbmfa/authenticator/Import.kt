package com.nbmfa.authenticator

import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLDecoder
import java.util.Base64

fun parseQuery(uri: String): Map<String, String> {
    val raw = try {
        URI(uri).rawQuery
    } catch (e: Exception) {
        uri.substringAfter('?', "")
    } ?: return emptyMap()
    return raw.split('&').mapNotNull { part ->
        val i = part.indexOf('=')
        if (i < 0) null else URLDecoder.decode(part.substring(0, i), "UTF-8") to URLDecoder.decode(part.substring(i + 1), "UTF-8")
    }.toMap()
}

private fun varint(buf: ByteArray, start: Int): Pair<Long, Int> {
    var v = 0L
    var shift = 0
    var i = start
    while (true) {
        val b = buf[i++].toInt() and 0xFF
        v = v or ((b and 127).toLong() shl shift)
        shift += 7
        if (b and 128 == 0) break
    }
    return v to i
}

fun parseMigration(uri: String): List<Account> {
    val data = parseQuery(uri)["data"] ?: throw IllegalArgumentException("不是有效的迁移二维码")
    val buf = try {
        Base64.getUrlDecoder().decode(data)
    } catch (e: Exception) {
        Base64.getDecoder().decode(data.replace('-', '+').replace('_', '/'))
    }
    val out = ArrayList<Account>()
    var i = 0
    while (i < buf.size) {
        val (key, next) = varint(buf, i)
        val field = (key ushr 3).toInt()
        val wire = (key and 7).toInt()
        if (wire == 2) {
            val (len, st) = varint(buf, next)
            if (field == 1) out.addAll(parseParams(buf.copyOfRange(st, st + len.toInt())))
            i = st + len.toInt()
        } else if (wire == 0) {
            i = varint(buf, next).second
        } else {
            throw IllegalArgumentException("迁移二维码格式无法识别")
        }
    }
    return out.filter { it.secret.isNotEmpty() }
}

private fun parseParams(b: ByteArray): List<Account> {
    var secret = ByteArray(0)
    var name = ""
    var issuer = ""
    var algorithm = 1
    var digits = 1
    var type = 2
    var i = 0
    while (i < b.size) {
        val (key, next) = varint(b, i)
        val field = (key ushr 3).toInt()
        if ((key and 7).toInt() == 2) {
            val (len, st) = varint(b, next)
            val v = b.copyOfRange(st, st + len.toInt())
            when (field) {
                1 -> secret = v
                2 -> name = String(v, Charsets.UTF_8)
                3 -> issuer = String(v, Charsets.UTF_8)
            }
            i = st + len.toInt()
        } else {
            val (v, end) = varint(b, next)
            when (field) {
                4 -> algorithm = v.toInt()
                5 -> digits = v.toInt()
                6 -> type = v.toInt()
            }
            i = end
        }
    }
    // type 2 是 TOTP；1 是 HOTP，计数器不可用，跳过
    if (type != 2) return emptyList()
    return listOf(
        make(
            issuer, name, base64ToBase32(secret),
            listOf("SHA1", "SHA1", "SHA256", "SHA512").getOrElse(algorithm) { "SHA1" },
            listOf(6, 6, 8).getOrElse(digits) { 8 },
            30,
        )
    )
}

fun make(issuer: String, label: String, secret: String, algorithm: String, digits: Int, period: Int): Account {
    val acc = if (label.contains(':')) label.substringAfter(':') else label
    return Account(
        id = newId(),
        issuer = issuer.ifEmpty { label.substringBefore(':').trim() }.ifEmpty { "未命名" },
        account = acc.trim(),
        secret = secret.replace(Regex("\\s"), "").trimEnd('=').uppercase(),
        algorithm = algoName(algorithm),
        digits = digits,
        period = period,
    )
}

fun parseUri(uri: String): Account {
    val u = URI(uri.trim())
    if (u.scheme != "otpauth") throw IllegalArgumentException("不是有效的 otpauth 链接")
    val type = u.host?.lowercase()
    if (type == "hotp") throw IllegalArgumentException("暂不支持 HOTP 计数器二维码")
    if (type != "totp") throw IllegalArgumentException("不是有效的 otpauth 链接")
    val label = URLDecoder.decode(u.rawPath.orEmpty().removePrefix("/"), "UTF-8")
    val q = parseQuery(uri)
    val secret = q["secret"] ?: throw IllegalArgumentException("链接里缺少密钥")
    val alg = algoName(q["algorithm"])
    val digits = q["digits"]?.toIntOrNull()?.takeIf { it == 6 || it == 8 } ?: 6
    val period = q["period"]?.toIntOrNull()?.takeIf { it > 0 } ?: 30
    val issuer = q["issuer"] ?: ""
    return make(issuer, label, secret, alg, digits, period)
}

fun parseText(text: String): List<Account> {
    val trimmed = text.trim()
    if (trimmed.startsWith("{") || trimmed.startsWith("[")) return parseJson(trimmed)
    val lines = trimmed.split(Regex("\\r?\\n")).map { it.trim() }.filter { it.isNotEmpty() }
    val links = lines.filter { it.contains("otpauth://") }
    if (links.isNotEmpty()) {
        return links.mapNotNull { line ->
            val m = Regex("otpauth://[^\\s\"',]+").find(line) ?: return@mapNotNull null
            parseUri(m.value)
        }
    }
    if (lines.isEmpty()) return emptyList()
    val rows = lines.map { it.split(',').map { c -> c.trim().trim('"') } }
    val head = rows.first().map { it.lowercase() }
    val si = head.indexOf("secret")
    if (si < 0) throw IllegalArgumentException("文件里没有找到密钥")
    fun col(vararg names: String) = head.indexOfFirst { it in names }
    val ii = col("issuer", "service")
    val ai = col("account", "label", "email", "username")
    return rows.drop(1).filter { it.size > si }.map { r ->
        make(if (ii < 0) "" else r.getOrElse(ii) { "" }, if (ai < 0) "" else r.getOrElse(ai) { "" }, r[si], "SHA1", 6, 30)
    }
}

private fun parseJson(json: String): List<Account> {
    val parsed = org.json.JSONTokener(json).nextValue()
    val rows: List<JSONObject> = when (parsed) {
        is JSONArray -> List(parsed.length()) { parsed.getJSONObject(it) }
        is JSONObject -> {
            val arr = parsed.optJSONArray("accounts") ?: parsed.optJSONArray("items") ?: parsed.optJSONArray("data")
            if (arr != null) List(arr.length()) { arr.getJSONObject(it) } else emptyList()
        }
        else -> emptyList()
    }
    return rows.flatMap { r ->
        val link = r.optString("uri").ifEmpty { r.optString("otpauth") }
        when {
            link.isNotEmpty() -> listOf(parseUri(link))
            r.optString("secret").isNotEmpty() -> listOf(
                make(
                    r.optString("issuer").ifEmpty { r.optString("name") },
                    r.optString("account").ifEmpty { r.optString("label") }.ifEmpty { r.optString("email") }.ifEmpty { r.optString("name") },
                    r.optString("secret"),
                    r.optString("algorithm").ifEmpty { "SHA1" },
                    r.optString("digits").toIntOrNull()?.takeIf { it > 0 } ?: 6,
                    r.optString("period").toIntOrNull()?.takeIf { it > 0 } ?: 30,
                )
            )
            else -> emptyList()
        }
    }
}

fun parseScan(raw: String): List<Account> {
    val t = raw.trim()
    if (t.startsWith("otpauth-migration://")) return parseMigration(t)
    return listOf(parseUri(t))
}

fun newAccount(issuer: String, account: String, secret: String): Account {
    if (!Regex("^[A-Z2-7\\s=]+$", RegexOption.IGNORE_CASE).matches(secret)) {
        throw IllegalArgumentException("密钥只能是 A-Z 和 2-7")
    }
    return make(issuer, account, secret, "SHA1", 6, 30)
}
