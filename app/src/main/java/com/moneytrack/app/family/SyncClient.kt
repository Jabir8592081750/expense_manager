package com.moneytrack.app.family

import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

class SyncException(message: String, val code: Int = 0) : IOException(message)

/** Talks to api.php on the user's own Hostinger site. Blocking: call from Dispatchers.IO. */
class SyncClient(private val baseUrl: String, private val token: String = "") {

    private fun endpoint(): URL {
        var u = baseUrl.trim().trimEnd('/')
        if (!u.startsWith("https://")) u = "https://" + u.removePrefix("http://")
        if (!u.endsWith(".php")) u += "/api.php"
        return URL(u)
    }

    fun call(action: String, body: JSONObject = JSONObject()): JSONObject {
        body.put("action", action)
        val conn = endpoint().openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 15_000
            conn.readTimeout = 30_000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            conn.setRequestProperty("Accept", "application/json")
            if (token.isNotEmpty()) conn.setRequestProperty("Authorization", "Bearer $token")
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""
            val json = runCatching { JSONObject(text) }.getOrNull()
                ?: throw SyncException(if (code == 404) "Server not found. Check the address." else "Server didn't reply correctly (HTTP $code)", code)
            if (!json.optBoolean("ok")) throw SyncException(json.optString("error", "Server error (HTTP $code)"), code)
            return json
        } finally {
            conn.disconnect()
        }
    }
}
