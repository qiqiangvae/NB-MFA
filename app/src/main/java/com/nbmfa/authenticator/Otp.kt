package com.nbmfa.authenticator

import java.net.URLEncoder
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.math.floor
import kotlin.math.pow

private const val B32 = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"

fun base32Decode(input: String): ByteArray {
    val s = input.uppercase().replace(Regex("[\\s=]"), "")
    var bits = 0
    var value = 0
    val out = ArrayList<Byte>()
    for (ch in s) {
        val idx = B32.indexOf(ch)
        if (idx < 0) throw IllegalArgumentException("密钥只能是 A-Z 和 2-7")
        value = (value shl 5) or idx
        bits += 5
        if (bits >= 8) {
            out.add(((value ushr (bits - 8)) and 0xFF).toByte())
            bits -= 8
        }
    }
    return out.toByteArray()
}

fun base64ToBase32(bytes: ByteArray): String {
    var bits = 0
    var value = 0
    val out = StringBuilder()
    for (byte in bytes) {
        value = (value shl 8) or (byte.toInt() and 0xFF)
        bits += 8
        while (bits >= 5) {
            out.append(B32[(value ushr (bits - 5)) and 31])
            bits -= 5
        }
    }
    if (bits > 0) out.append(B32[(value shl (5 - bits)) and 31])
    return out.toString()
}

fun totpCode(secret: String, algorithm: String, digits: Int, period: Int, timeSec: Long): String {
    val key = base32Decode(secret)
    val counter = timeSec / period
    val msg = ByteArray(8)
    for (i in 7 downTo 0) msg[i] = ((counter ushr ((7 - i) * 8)) and 0xFF).toByte()
    val macName = when (algorithm) {
        "SHA256" -> "HmacSHA256"
        "SHA512" -> "HmacSHA512"
        else -> "HmacSHA1"
    }
    val mac = Mac.getInstance(macName)
    mac.init(SecretKeySpec(key, macName))
    val h = mac.doFinal(msg)
    val off = h[h.size - 1].toInt() and 0x0F
    val bin = ((h[off].toInt() and 0x7F) shl 24) or
        ((h[off + 1].toInt() and 0xFF) shl 16) or
        ((h[off + 2].toInt() and 0xFF) shl 8) or
        (h[off + 3].toInt() and 0xFF)
    val mod = 10.0.pow(digits).toInt()
    return (bin % mod).toString().padStart(digits, '0')
}

data class CodeState(val code: String, val step: Long, val left: Int)

fun codeAt(acc: Account, nowMs: Long): CodeState {
    val sec = floor(nowMs / 1000.0).toLong()
    val step = sec / acc.period
    val start = (step * acc.period)
    val code = totpCode(acc.secret, acc.algorithm, acc.digits, acc.period, start)
    return CodeState(code, step, ((step + 1) * acc.period - sec).toInt())
}

private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

fun toUri(acc: Account): String {
    val label = if (acc.issuer.isNotEmpty()) "${enc(acc.issuer)}:${enc(acc.account)}" else enc(acc.account)
    val params = buildList {
        add("secret=${acc.secret}")
        if (acc.issuer.isNotEmpty()) add("issuer=${enc(acc.issuer)}")
        add("algorithm=${acc.algorithm}")
        add("digits=${acc.digits}")
        add("period=${acc.period}")
    }.joinToString("&")
    return "otpauth://totp/$label?$params"
}
