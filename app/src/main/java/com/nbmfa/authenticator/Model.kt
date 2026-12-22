package com.nbmfa.authenticator

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

val ALGORITHMS = listOf("SHA1", "SHA256", "SHA512")

data class Account(
    val id: String,
    val issuer: String,
    val account: String,
    val secret: String,
    val algorithm: String,
    val digits: Int,
    val period: Int,
)

fun newId(): String = UUID.randomUUID().toString()

fun Account.toJson(): JSONObject = JSONObject()
    .put("id", id)
    .put("issuer", issuer)
    .put("account", account)
    .put("secret", secret)
    .put("algorithm", algorithm)
    .put("digits", digits)
    .put("period", period)

fun accountFromJson(o: JSONObject): Account = Account(
    id = o.optString("id").ifEmpty { newId() },
    issuer = o.optString("issuer"),
    account = o.optString("account"),
    secret = o.optString("secret"),
    algorithm = algoName(o.optString("algorithm")),
    digits = o.optInt("digits", 6).let { if (it == 6 || it == 8) it else 6 },
    period = o.optInt("period", 30).let { if (it > 0) it else 30 },
)

fun accountsToJson(list: List<Account>): String = JSONArray().apply { list.forEach { put(it.toJson()) } }.toString()

fun accountsFromJson(s: String): List<Account> {
    val arr = JSONArray(s)
    return List(arr.length()) { accountFromJson(arr.getJSONObject(it)) }
}

fun algoName(a: String?): String {
    val up = (a ?: "SHA1").uppercase()
    return if (up == "SHA256" || up == "SHA512") up else "SHA1"
}
