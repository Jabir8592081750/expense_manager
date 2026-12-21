package com.moneytrack.app.account

import android.content.Context
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Fixed backend for account login + snapshot restore/backup (items 1 & 2). */
object AccountApi {
    const val BASE_URL = "https://srv2263680.hstgr.cloud/api.php"
}

class AccountException(message: String, val code: Int = 0) : IOException(message)

data class LoginResult(val token: String, val email: String, val hasSnapshot: Boolean, val version: Int)

/** Blocking HTTP client; call from Dispatchers.IO. */
class AccountClient(private val token: String = "") {

    fun login(email: String, password: String): LoginResult {
        val r = call("login", JSONObject().put("email", email).put("password", password))
        return LoginResult(
            token = r.optString("token"),
            email = r.optString("email"),
            hasSnapshot = r.optBoolean("hasSnapshot"),
            version = r.optInt("version"),
        )
    }

    /** The account's snapshot JSON, or null if the account has none yet. */
    fun pull(): JSONObject? {
        val r = call("pull")
        return if (r.isNull("snapshot")) null else r.optJSONObject("snapshot")
    }

    fun push(snapshot: JSONObject): Int {
        val r = call("push", JSONObject().put("snapshot", snapshot))
        return r.optInt("version")
    }

    fun logout() = runCatching { call("logout") }

    private fun call(action: String, body: JSONObject = JSONObject()): JSONObject {
        body.put("action", action)
        val conn = (URL(AccountApi.BASE_URL).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 30_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
            if (token.isNotEmpty()) setRequestProperty("Authorization", "Bearer $token")
        }
        try {
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""
            val json = runCatching { JSONObject(text) }.getOrNull()
                ?: throw AccountException("Server didn't reply correctly (HTTP $code)", code)
            if (!json.optBoolean("ok")) throw AccountException(json.optString("error", "Server error (HTTP $code)"), code)
            return json
        } finally {
            conn.disconnect()
        }
    }
}

/** Remembers the signed-in account token so backup/restore can run after launch. */
class AccountStore(context: Context) {
    private val sp = context.getSharedPreferences("account", Context.MODE_PRIVATE)

    val token: String get() = sp.getString(KEY_TOKEN, "") ?: ""
    val email: String get() = sp.getString(KEY_EMAIL, "") ?: ""
    val signedIn: Boolean get() = token.isNotEmpty()

    fun save(token: String, email: String) {
        sp.edit().putString(KEY_TOKEN, token).putString(KEY_EMAIL, email).apply()
    }

    fun clear() { sp.edit().remove(KEY_TOKEN).apply() }

    private companion object {
        const val KEY_TOKEN = "token"
        const val KEY_EMAIL = "email"
    }
}
