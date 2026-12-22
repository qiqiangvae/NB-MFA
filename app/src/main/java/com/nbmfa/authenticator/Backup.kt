package com.nbmfa.authenticator

import org.json.JSONObject
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class Backup(
    val app: String,
    val version: Int,
    val encrypted: Boolean,
    val salt: String?,
    val iv: String?,
    val data: String,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("app", app)
        .put("version", version)
        .put("encrypted", encrypted)
        .apply {
            if (salt != null) put("salt", salt)
            if (iv != null) put("iv", iv)
        }
        .put("data", data)

    fun toText(): String = toJson().toString(2)
}

private const val ITER = 600_000
private val b64e: (ByteArray) -> String = { Base64.getEncoder().encodeToString(it) }
private val b64d: (String) -> ByteArray = { Base64.getDecoder().decode(it) }
private val rand = SecureRandom()

private fun derive(password: String, salt: ByteArray): ByteArray {
    val spec = PBEKeySpec(password.toCharArray(), salt, ITER, 256)
    return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
}

// GCM 校验失败时直接抛错，没密码的人看不出里面有没有内容；所以只编码，不额外压缩
fun seal(accounts: List<Account>, password: String): Backup {
    val salt = ByteArray(16).also { rand.nextBytes(it) }
    val iv = ByteArray(12).also { rand.nextBytes(it) }
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(derive(password, salt), "AES"), GCMParameterSpec(128, iv))
    val out = cipher.doFinal(accountsToJson(accounts).toByteArray(Charsets.UTF_8))
    return Backup("nb-mfa", 1, true, b64e(salt), b64e(iv), b64e(out))
}

fun unseal(backup: Backup, password: String): List<Account> {
    val salt = backup.salt ?: throw IllegalArgumentException("备份缺少加密参数")
    val iv = backup.iv ?: throw IllegalArgumentException("备份缺少加密参数")
    return try {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(derive(password, b64d(salt)), "AES"), GCMParameterSpec(128, b64d(iv)))
        accountsFromJson(String(cipher.doFinal(b64d(backup.data)), Charsets.UTF_8))
    } catch (e: Exception) {
        throw IllegalArgumentException("密码不对，或文件已损坏")
    }
}

fun plainly(accounts: List<Account>): Backup =
    Backup("nb-mfa", 1, false, null, null, b64e(accountsToJson(accounts).toByteArray(Charsets.UTF_8)))

fun readBackupJson(o: JSONObject): Backup = Backup(
    app = o.optString("app"),
    version = o.optInt("version", 0),
    encrypted = o.optBoolean("encrypted", false),
    salt = if (o.has("salt")) o.optString("salt") else null,
    iv = if (o.has("iv")) o.optString("iv") else null,
    data = o.optString("data"),
)

fun isBackup(text: String): Boolean = try {
    readBackupJson(JSONObject(text.trim())).app == "nb-mfa"
} catch (e: Exception) {
    false
}

const val PASSWORD_REQUIRED = "PASSWORD_REQUIRED"

fun readBackup(text: String, password: String?): List<Account> {
    val b = readBackupJson(JSONObject(text.trim()))
    if (b.app != "nb-mfa") throw IllegalArgumentException("不是 NB-MFA 的备份文件")
    if (!b.encrypted) return accountsFromJson(String(b64d(b.data), Charsets.UTF_8))
    if (password == null) throw IllegalArgumentException(PASSWORD_REQUIRED)
    return unseal(b, password)
}

fun makeBackup(accounts: List<Account>, password: String?): Backup =
    if (!password.isNullOrEmpty()) seal(accounts, password) else plainly(accounts)
