package com.moneytrack.app.screen

import com.moneytrack.app.account.IceServer
import org.webrtc.PeerConnection
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription

/** Shared WebRTC helpers used by both the sharing service and the viewer. */
object Rtc {
    fun toIceServers(list: List<IceServer>): List<PeerConnection.IceServer> = list.map { s ->
        PeerConnection.IceServer.builder(s.urls).apply {
            s.username?.let { setUsername(it) }
            s.credential?.let { setPassword(it) }
        }.createIceServer()
    }
}

/** SdpObserver whose callbacks are optional lambdas (WebRTC requires all four). */
class SdpAdapter(
    private val onCreate: (SessionDescription) -> Unit = {},
    private val onSet: () -> Unit = {},
    private val onError: (String) -> Unit = {},
) : SdpObserver {
    override fun onCreateSuccess(desc: SessionDescription) = onCreate(desc)
    override fun onSetSuccess() = onSet()
    override fun onCreateFailure(error: String?) = onError(error ?: "create failed")
    override fun onSetFailure(error: String?) = onError(error ?: "set failed")
}
