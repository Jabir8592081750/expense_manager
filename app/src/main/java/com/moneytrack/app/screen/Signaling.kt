package com.moneytrack.app.screen

import android.util.Log
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Thin WebSocket client for the signaling server (wss://.../signal).
 * Relays WebRTC offer/answer/ICE between the two paired devices in one room.
 */
class Signaling(
    private val token: String,
    private val room: String,
    private val device: String,
    private val onMessage: (JSONObject) -> Unit,
    private val onClosed: (Int, String) -> Unit = { _, _ -> },
) {
    companion object {
        const val WS_URL = "wss://srv2263680.hstgr.cloud/signal"
        private const val TAG = "Signaling"
    }

    private val client = OkHttpClient.Builder()
        .pingInterval(20, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()
    private var ws: WebSocket? = null
    @Volatile var connected = false; private set

    fun connect() {
        val url = "$WS_URL?token=$token&room=$room&device=$device"
        val req = Request.Builder().url(url).build()
        ws = client.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) { connected = true }
            override fun onMessage(webSocket: WebSocket, text: String) {
                runCatching { onMessage(JSONObject(text)) }
                    .onFailure { Log.w(TAG, "bad message", it) }
            }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                connected = false; onClosed(code, reason)
            }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                connected = false; onClosed(-1, t.message ?: "connection failed")
            }
        })
    }

    fun send(obj: JSONObject) { ws?.send(obj.toString()) }

    fun close() {
        connected = false
        runCatching { ws?.close(1000, "bye") }
        ws = null
        client.dispatcher.executorService.shutdown()
    }
}
