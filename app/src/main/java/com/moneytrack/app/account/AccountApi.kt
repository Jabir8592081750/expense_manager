package com.moneytrack.app.account

import android.content.Context
import org.json.JSONArray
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

/** A paired device. role "host" = this phone can be viewed; "viewer" = this phone can view the peer. */
data class DevicePair(val roomId: String, val role: String, val peerLabel: String) {
    val isHost get() = role == "host"
    val isViewer get() = role == "viewer"
}

/** One ICE server entry for WebRTC (STUN or TURN). */
data class IceServer(val urls: List<String>, val username: String?, val credential: String?)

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

    // --- Device pairing for screen viewing (item 8) ---

    /** On the phone to be viewed: returns a 6-digit code the viewer enters. */
    fun pairStart(label: String): String =
        call("pair_start", JSONObject().put("label", label)).optString("code")

    /** On the viewing phone: redeem the code, returns the new pair. */
    fun pairClaim(code: String, label: String): DevicePair {
        val r = call("pair_claim", JSONObject().put("code", code).put("label", label))
        return DevicePair(r.optString("roomId"), r.optString("role", "viewer"), r.optString("peerLabel"))
    }

    fun listPairs(): List<DevicePair> {
        val arr = call("pairs").optJSONArray("pairs") ?: JSONArray()
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            DevicePair(o.optString("roomId"), o.optString("role"), o.optString("peerLabel"))
        }
    }

    fun unpair(roomId: String) = runCatching { call("unpair", JSONObject().put("roomId", roomId)) }

    /** Fresh ICE servers (STUN + time-limited TURN credentials) for a WebRTC session. */
    fun iceServers(): List<IceServer> {
        val arr = call("ice").optJSONArray("iceServers") ?: JSONArray()
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            val urls = when (val u = o.opt("urls")) {
                is JSONArray -> (0 until u.length()).map { i -> u.getString(i) }
                else -> listOf(u.toString())
            }
            IceServer(urls, o.optString("username").ifEmpty { null }, o.optString("credential").ifEmpty { null })
        }
    }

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
