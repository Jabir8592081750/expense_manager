package com.moneytrack.app.screen

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.media.projection.MediaProjection
import android.os.IBinder
import android.util.DisplayMetrics
import android.util.Log
import androidx.core.app.NotificationCompat
import com.moneytrack.app.R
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
import org.webrtc.ScreenCapturerAndroid
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import java.util.concurrent.Executors

/**
 * Runs on the VIEWED device. Started once (after the user grants screen capture); keeps the
 * MediaProjection alive so a paired viewer can connect later without re-prompting. A viewer
 * connecting makes [IndicatorOverlay] appear; it is hidden again when the viewer leaves.
 */
class ScreenShareService : Service() {

    companion object {
        const val EXTRA_RESULT_CODE = "resultCode"
        const val EXTRA_DATA = "data"
        const val EXTRA_TOKEN = "token"
        const val EXTRA_ROOM = "room"
        private const val CHANNEL = "screen_share"
        private const val NOTIF_ID = 42
        private const val TAG = "ScreenShareService"

        fun start(ctx: Context, resultCode: Int, data: Intent, token: String, room: String) {
            val i = Intent(ctx, ScreenShareService::class.java)
                .putExtra(EXTRA_RESULT_CODE, resultCode)
                .putExtra(EXTRA_DATA, data)
                .putExtra(EXTRA_TOKEN, token)
                .putExtra(EXTRA_ROOM, room)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) ctx.startForegroundService(i) else ctx.startService(i)
        }

        fun stop(ctx: Context) = ctx.stopService(Intent(ctx, ScreenShareService::class.java))
    }

    private val work = Executors.newSingleThreadExecutor()
    private lateinit var eglBase: EglBase
    private var factory: PeerConnectionFactory? = null
    private var capturer: ScreenCapturerAndroid? = null
    private var videoSource: VideoSource? = null
    private var videoTrack: VideoTrack? = null
    private var surfaceHelper: SurfaceTextureHelper? = null
    private var pc: PeerConnection? = null
    private var signaling: Signaling? = null
    private val overlay by lazy { IndicatorOverlay(this) }
    private var token = ""
    private var room = ""

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) { stopSelf(); return START_NOT_STICKY }
        startForeground(NOTIF_ID, notification())
        token = intent.getStringExtra(EXTRA_TOKEN) ?: ""
        room = intent.getStringExtra(EXTRA_ROOM) ?: ""
        val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, 0)
        val data = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
            intent.getParcelableExtra(EXTRA_DATA, Intent::class.java)
        else @Suppress("DEPRECATION") intent.getParcelableExtra(EXTRA_DATA)
        if (data == null || token.isEmpty() || room.isEmpty()) { stopSelf(); return START_NOT_STICKY }
        work.execute { setup(resultCode, data) }
        return START_STICKY
    }

    private fun setup(resultCode: Int, data: Intent) {
        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(applicationContext).createInitializationOptions()
        )
        eglBase = EglBase.create()
        factory = PeerConnectionFactory.builder()
            .setVideoEncoderFactory(DefaultVideoEncoderFactory(eglBase.eglBaseContext, true, true))
            .setVideoDecoderFactory(DefaultVideoDecoderFactory(eglBase.eglBaseContext))
            .createPeerConnectionFactory()

        val metrics = DisplayMetrics().also {
            @Suppress("DEPRECATION")
            (getSystemService(Context.WINDOW_SERVICE) as android.view.WindowManager).defaultDisplay.getRealMetrics(it)
        }
        // Cap the streamed resolution to keep bandwidth reasonable.
        val scale = if (maxOf(metrics.widthPixels, metrics.heightPixels) > 1280)
            1280f / maxOf(metrics.widthPixels, metrics.heightPixels) else 1f
        val w = (metrics.widthPixels * scale).toInt()
        val h = (metrics.heightPixels * scale).toInt()

        capturer = ScreenCapturerAndroid(data, object : MediaProjection.Callback() {
            override fun onStop() { Log.i(TAG, "projection stopped"); stopSelf() }
        })
        surfaceHelper = SurfaceTextureHelper.create("screen-capture", eglBase.eglBaseContext)
        videoSource = factory!!.createVideoSource(true)
        capturer!!.initialize(surfaceHelper, applicationContext, videoSource!!.capturerObserver)
        capturer!!.startCapture(w, h, 15)
        videoTrack = factory!!.createVideoTrack("screen", videoSource)

        signaling = Signaling(token, room, "viewed", ::onSignal) { _, _ -> }
        signaling!!.connect()
    }

    private fun onSignal(msg: JSONObject) = work.execute {
        when (msg.optString("type")) {
            // A viewer joined (or re-requested): offer our screen.
            "peer-join", "req-offer" -> { showIndicator(); createOffer() }
            "answer" -> pc?.setRemoteDescription(
                SdpAdapter(onError = { Log.w(TAG, "setRemote: $it") }),
                SessionDescription(SessionDescription.Type.ANSWER, msg.optString("sdp"))
            )
            "candidate" -> pc?.addIceCandidate(
                IceCandidate(msg.optString("sdpMid"), msg.optInt("sdpMLineIndex"), msg.optString("candidate"))
            )
            "peer-leave" -> { hideIndicator(); closePeer() }
        }
    }

    private fun createOffer() {
        closePeer()
        val ice = runCatching { AccountClient(token).iceServers() }.getOrDefault(emptyList())
        val config = PeerConnection.RTCConfiguration(Rtc.toIceServers(ice)).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
        }
        pc = factory!!.createPeerConnection(config, object : PeerConnection.Observer {
            override fun onIceCandidate(c: IceCandidate) {
                signaling?.send(JSONObject().put("type", "candidate")
                    .put("candidate", c.sdp).put("sdpMid", c.sdpMid).put("sdpMLineIndex", c.sdpMLineIndex))
            }
            override fun onConnectionChange(s: PeerConnection.PeerConnectionState) {
                if (s == PeerConnection.PeerConnectionState.DISCONNECTED ||
                    s == PeerConnection.PeerConnectionState.FAILED ||
                    s == PeerConnection.PeerConnectionState.CLOSED) hideIndicator()
            }
            override fun onIceCandidatesRemoved(c: Array<out IceCandidate>?) {}
            override fun onSignalingChange(s: PeerConnection.SignalingState?) {}
            override fun onIceConnectionChange(s: PeerConnection.IceConnectionState?) {}
            override fun onIceConnectionReceivingChange(b: Boolean) {}
            override fun onIceGatheringChange(s: PeerConnection.IceGatheringState?) {}
            override fun onAddStream(s: MediaStream?) {}
            override fun onRemoveStream(s: MediaStream?) {}
            override fun onDataChannel(d: org.webrtc.DataChannel?) {}
            override fun onRenegotiationNeeded() {}
            override fun onAddTrack(r: RtpReceiver?, s: Array<out MediaStream>?) {}
        }) ?: return
        pc!!.addTrack(videoTrack, listOf("screen"))
        pc!!.createOffer(SdpAdapter(onCreate = { desc ->
            pc!!.setLocalDescription(SdpAdapter(), desc)
            signaling?.send(JSONObject().put("type", "offer").put("sdp", desc.description))
        }), MediaConstraints())
    }

    private fun closePeer() { pc?.let { runCatching { it.close() } }; pc = null }
    private fun showIndicator() = overlay.show()
    private fun hideIndicator() = overlay.hide()

    override fun onDestroy() {
        closePeer()
        runCatching { signaling?.close() }
        runCatching { capturer?.stopCapture() }
        runCatching { capturer?.dispose() }
        runCatching { videoSource?.dispose() }
        runCatching { surfaceHelper?.dispose() }
        runCatching { factory?.dispose() }
        if (this::eglBase.isInitialized) runCatching { eglBase.release() }
        hideIndicator()
        work.shutdown()
        super.onDestroy()
    }

    private fun notification(): Notification {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CHANNEL) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL, "Screen sharing", NotificationManager.IMPORTANCE_LOW)
                )
            }
        }
        return NotificationCompat.Builder(this, CHANNEL)
            .setContentTitle("Screen sharing is enabled")
            .setContentText("A paired device can view this screen. You'll see an on-screen badge whenever it's being watched.")
            .setSmallIcon(R.mipmap.ic_launcher)
            .setOngoing(true)
            .build()
    }
}
