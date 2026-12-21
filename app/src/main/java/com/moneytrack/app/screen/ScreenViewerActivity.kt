package com.moneytrack.app.screen

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.util.Log
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import com.moneytrack.app.account.AccountClient
import org.json.JSONObject
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack
import java.util.concurrent.Executors

/** Runs on the VIEWING device: shows the paired phone's live screen. */
class ScreenViewerActivity : Activity() {

    companion object {
        const val EXTRA_TOKEN = "token"
        const val EXTRA_ROOM = "room"
        private const val TAG = "ScreenViewer"
    }

    private val work = Executors.newSingleThreadExecutor()
    private lateinit var eglBase: EglBase
    private lateinit var renderer: SurfaceViewRenderer
    private lateinit var status: TextView
    private var factory: PeerConnectionFactory? = null
    private var pc: PeerConnection? = null
    private var signaling: Signaling? = null
    private var remoteTrack: VideoTrack? = null
    private var token = ""
    private var room = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        token = intent.getStringExtra(EXTRA_TOKEN) ?: ""
        room = intent.getStringExtra(EXTRA_ROOM) ?: ""
        if (token.isEmpty() || room.isEmpty()) { finish(); return }

        eglBase = EglBase.create()
        renderer = SurfaceViewRenderer(this).apply {
            init(eglBase.eglBaseContext, null)
            setEnableHardwareScaler(true)
        }
        status = TextView(this).apply {
            text = "Connecting…"; setTextColor(Color.WHITE); textSize = 16f
            setPadding(40, 40, 40, 40)
        }
        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            addView(renderer, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            addView(status)
        }
        setContentView(root)

        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(applicationContext).createInitializationOptions()
        )
        factory = PeerConnectionFactory.builder()
            .setVideoEncoderFactory(DefaultVideoEncoderFactory(eglBase.eglBaseContext, true, true))
            .setVideoDecoderFactory(DefaultVideoDecoderFactory(eglBase.eglBaseContext))
            .createPeerConnectionFactory()

        signaling = Signaling(token, room, "viewer", ::onSignal) { _, reason ->
            runOnUiThread { status.text = "Disconnected: $reason" }
        }
        signaling!!.connect()
        // Ask the viewed device to send its screen.
        work.execute {
            Thread.sleep(400)
            signaling?.send(JSONObject().put("type", "req-offer"))
        }
    }

    private fun onSignal(msg: JSONObject) = work.execute {
        when (msg.optString("type")) {
            "offer" -> onOffer(msg.optString("sdp"))
            "candidate" -> pc?.addIceCandidate(
                IceCandidate(msg.optString("sdpMid"), msg.optInt("sdpMLineIndex"), msg.optString("candidate"))
            )
            "peer-leave" -> runOnUiThread { status.text = "The other phone stopped sharing." }
        }
    }

    private fun onOffer(sdp: String) {
        val ice = runCatching { AccountClient(token).iceServers() }.getOrDefault(emptyList())
        val config = PeerConnection.RTCConfiguration(Rtc.toIceServers(ice)).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
        }
        pc = factory!!.createPeerConnection(config, object : PeerConnection.Observer {
            override fun onIceCandidate(c: IceCandidate) {
                signaling?.send(JSONObject().put("type", "candidate")
                    .put("candidate", c.sdp).put("sdpMid", c.sdpMid).put("sdpMLineIndex", c.sdpMLineIndex))
            }
            override fun onAddTrack(r: RtpReceiver?, streams: Array<out MediaStream>?) {
                (r?.track() as? VideoTrack)?.let { t ->
                    remoteTrack = t
                    runOnUiThread { status.text = ""; t.addSink(renderer) }
                }
            }
            override fun onIceConnectionChange(s: PeerConnection.IceConnectionState?) {
                if (s == PeerConnection.IceConnectionState.CONNECTED) runOnUiThread { status.text = "" }
            }
            override fun onIceCandidatesRemoved(c: Array<out IceCandidate>?) {}
            override fun onSignalingChange(s: PeerConnection.SignalingState?) {}
            override fun onIceConnectionReceivingChange(b: Boolean) {}
            override fun onIceGatheringChange(s: PeerConnection.IceGatheringState?) {}
            override fun onConnectionChange(s: PeerConnection.PeerConnectionState?) {}
            override fun onAddStream(s: MediaStream?) {}
            override fun onRemoveStream(s: MediaStream?) {}
            override fun onDataChannel(d: org.webrtc.DataChannel?) {}
            override fun onRenegotiationNeeded() {}
        }) ?: run { runOnUiThread { Toast.makeText(this, "Could not connect", Toast.LENGTH_SHORT).show() }; return }

        pc!!.setRemoteDescription(
            SdpAdapter(onSet = {
                pc!!.createAnswer(SdpAdapter(onCreate = { ans ->
                    pc!!.setLocalDescription(SdpAdapter(), ans)
                    signaling?.send(JSONObject().put("type", "answer").put("sdp", ans.description))
                }), MediaConstraints())
            }, onError = { Log.w(TAG, "setRemote: $it") }),
            SessionDescription(SessionDescription.Type.OFFER, sdp)
        )
    }

    override fun onDestroy() {
        runCatching { remoteTrack?.removeSink(renderer) }
        runCatching { pc?.close() }
        runCatching { signaling?.close() }
        runCatching { renderer.release() }
        runCatching { factory?.dispose() }
        if (this::eglBase.isInitialized) runCatching { eglBase.release() }
        work.shutdown()
        super.onDestroy()
    }
}
