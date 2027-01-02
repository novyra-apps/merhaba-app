package com.liqa.app

import android.content.Context
import org.json.JSONObject
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoCapturer
import org.webrtc.VideoSource
import org.webrtc.VideoTrack

/**
 * Wraps a 1:1 WebRTC call: camera capture, peer connection, SDP/ICE exchange.
 * Signaling messages are handed to the caller via [SignalingHandler].
 */
class WebRtcClient(
    private val context: Context,
    private val handler: SignalingHandler
) {

    interface SignalingHandler {
        /** The call dropped and we are trying to bring it back; the screen should say so. */
        fun onReconnecting() {}
        /** The call came back after a reconnect attempt. */
        fun onReconnected() {}
        fun onLocalSdp(sdp: SessionDescription)
        fun onLocalIceCandidate(candidate: IceCandidate)
        fun onRemoteTrack()
        fun onConnectionFailed()
        fun onDataMessage(text: String) {}
        fun onDataOpen(open: Boolean) {}
    }

    val eglBase: EglBase = EglBase.create()

    private var factory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null

    /** Last ICE / connection state seen, and whether a local camera track exists. Read by the qa line. */
    @Volatile private var lastIce: String = "-"
    @Volatile private var lastConn: String = "-"
    @Volatile private var camOk: Boolean = false
    @Volatile private var sentBytes: Long = 0
    @Volatile private var recvBytes: Long = 0

    /** "ice:connected conn:connected a:1234 v:5678 cam:ok" — the whole call state in one line. */
    fun diagLine(): String {
        peerConnection?.getStats { report ->
            var a = 0L; var v = 0L
            for (st in report.statsMap.values) {
                val type = st.members["type"] as? String
                if (type == "outbound-rtp") (st.members["bytesSent"] as? Number)?.let { a += it.toLong() }
                if (type == "inbound-rtp") (st.members["bytesReceived"] as? Number)?.let { v += it.toLong() }
            }
            sentBytes = a; recvBytes = v
        }
        return "ice:$lastIce conn:$lastConn a:$sentBytes v:$recvBytes cam:" + (if (camOk) "ok" else "fail")
    }
    private var videoCapturer: VideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null
    private var localVideoTrack: VideoTrack? = null
    private var localAudioTrack: AudioTrack? = null
    private var videoSender: org.webrtc.RtpSender? = null
    private var audioSource: AudioSource? = null
    private var videoSource: VideoSource? = null

    private var remoteVideoTrack: VideoTrack? = null
    /** The last frame of the peer's video, for a report that needs to show what was on screen. */
    val peerFrame = FrameGrabber()
    private var dataChannel: DataChannel? = null
    private var pendingCandidates = mutableListOf<IceCandidate>()
    private var remoteDescriptionSet = false

    var micEnabled = true
        private set

    /** Beauty-filter hook for the outgoing camera frames (peer sees the filter). */
    private val beautyProcessor = BeautyProcessor()
    /**
     * Whether the beauty filter is really in the outgoing video path on this device. Without a phone in
     * hand this is the only way to tell: the processor is attached between the camera and the video
     * source, and if the device refuses it the call still works but every frame goes out untouched.
     * "unknown" means no call has started yet.
     */
    @Volatile var filterProcessorState: String = "unknown"
        private set

    var beautyFilter: MFilter
        get() = VideoFilterState.current
        set(f) { VideoFilterState.current = f }

    /**
     * ICE servers: free Google STUN only by default.
     *
     * TURN (relay) is needed for users behind symmetric NATs (~10-20% of calls).
     * We deliberately do NOT route calls through a public shared relay by
     * default: relayed media transits that third party. Media is DTLS-SRTP
     * encrypted end-to-end so a relay cannot read it, but we still prefer a
     * relay we operate. Recommended: coturn on the same free VPS as the
     * signaling server, then add it here:
     *
     *   PeerConnection.IceServer.builder("turn:YOUR-SERVER:3478")
     *       .setUsername("liqa")
     *       .setPassword("<coturn static auth secret>")
     *       .createIceServer()
     */
    @Volatile private var extraIce: List<IceEntry> = emptyList()

    /** Relay/STUN entries from the server; applied to the next call. */
    fun setExtraIceServers(list: List<IceEntry>) { extraIce = list }

    private fun iceServers(): List<PeerConnection.IceServer> {
        val base = listOf(
            PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer()
        )
        val extra = extraIce.map { e ->
            val b = PeerConnection.IceServer.builder(e.urls)
            if (e.username != null) b.setUsername(e.username)
            if (e.credential != null) b.setPassword(e.credential)
            b.createIceServer()
        }
        return base + extra
    }

    private fun cr(l: String) = CrashGuard.crumb(context, l)

    @Synchronized
    fun init() {
        if (factory != null) return
        cr("factory_init_begin")
        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(context)
                .createInitializationOptions()
        )
        // Diagnostic build: software codecs only (no MediaCodec), to rule out hardware encoder crashes.
        factory = PeerConnectionFactory.builder()
            .setVideoEncoderFactory(Vp8OnlyEncoderFactory())
            .setVideoDecoderFactory(Vp8OnlyDecoderFactory())
            .createPeerConnectionFactory()
        cr("factory_ready")
    }

    @Synchronized
    fun startLocalMedia(localRenderer: SurfaceViewRenderer, width: Int = 640, height: Int = 480) {
        val f = factory ?: return
        if (localVideoTrack != null) {
            // A previous call left the track alive: attach this call's renderer to it
            cr("local_media_reuse")
            attachLocalSink(localRenderer)
            return
        }
        cr("local_media_begin")

        surfaceTextureHelper = SurfaceTextureHelper.create("CaptureThread", eglBase.eglBaseContext)
        val enumerator = Camera2Enumerator(context)
        val deviceName = enumerator.deviceNames.firstOrNull { enumerator.isFrontFacing(it) }
            ?: enumerator.deviceNames.firstOrNull()
        if (deviceName == null) { cr("capture_no_device"); return }
        val capturer = enumerator.createCapturer(deviceName, null) ?: run { cr("capture_create_failed"); return }
        videoCapturer = capturer

        videoSource = f.createVideoSource(capturer.isScreencast)
        filterProcessorState = try {
            videoSource!!.setVideoProcessor(beautyProcessor); "attached"
        } catch (_: Exception) {
            cr("processor_unsupported"); "unsupported"
        }
        capturer.initialize(surfaceTextureHelper, context, videoSource!!.capturerObserver)
        cr("capture_start"); capturer.startCapture(width, height, 24); cr("capture_started")

        localVideoTrack = f.createVideoTrack("liqa_video", videoSource).apply {
            addSink(localRenderer)
        }
        camOk = true

        cr("audio_begin")
        audioSource = f.createAudioSource(MediaConstraints())
        localAudioTrack = f.createAudioTrack("liqa_audio", audioSource)
        cr("local_media_ready")
    }

    /** Show the local camera on another renderer too (the home-screen preview). */
    @Synchronized
    fun attachLocalSink(r: SurfaceViewRenderer) {
        try { localVideoTrack?.removeSink(r) } catch (_: Exception) {}
        try { localVideoTrack?.addSink(r) } catch (_: Exception) {}
    }

    @Synchronized
    fun detachLocalSink(r: SurfaceViewRenderer) { try { localVideoTrack?.removeSink(r) } catch (_: Exception) {} }

    @Synchronized
    fun createPeerConnection(remoteRenderer: SurfaceViewRenderer, initiator: Boolean = false) {
        val f = factory ?: return
        cr("pc_create_begin")
        closePeerConnectionOnly()

        val rtcConfig = PeerConnection.RTCConfiguration(iceServers()).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }

        peerConnection = f.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
            override fun onIceCandidate(candidate: IceCandidate) {
                handler.onLocalIceCandidate(candidate)
            }

            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}
            override fun onSignalingChange(state: PeerConnection.SignalingState?) {}
            override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) {}
            override fun onIceConnectionReceivingChange(receiving: Boolean) {}
            override fun onAddStream(stream: MediaStream?) {}
            override fun onRemoveStream(stream: MediaStream?) {}
            override fun onDataChannel(channel: DataChannel?) { if (channel != null) attachChannel(channel) }
            override fun onRenegotiationNeeded() {}

            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
                cr("ice_" + state)
                lastIce = state?.name?.lowercase() ?: "-"
                lastConn = lastIce
                val name = when (state) {
                    PeerConnection.IceConnectionState.CONNECTED -> "connected"
                    PeerConnection.IceConnectionState.DISCONNECTED -> "disconnected"
                    PeerConnection.IceConnectionState.FAILED -> "failed"
                    PeerConnection.IceConnectionState.CLOSED -> "closed"
                    else -> "other"
                }
                val (action, delay) = reconnect.onState(name, android.os.SystemClock.elapsedRealtime())
                when (action) {
                    ReconnectPolicy.Action.NONE -> if (name == "connected" && wasRecovering) {
                        wasRecovering = false
                        handler.onReconnected()
                    }
                    ReconnectPolicy.Action.SCHEDULE_RESTART -> {
                        wasRecovering = true
                        handler.onReconnecting()
                        mainHandler.removeCallbacks(restartRunnable)
                        mainHandler.postDelayed(restartRunnable, delay)
                    }
                    ReconnectPolicy.Action.RESTART_NOW -> {
                        wasRecovering = true
                        handler.onReconnecting()
                        restartIce()
                    }
                    ReconnectPolicy.Action.GIVE_UP -> handler.onConnectionFailed()
                }
                if (name == "connected" || name == "disconnected" || name == "failed") {
                    applyQuality(VideoQuality.forNetwork(cellular = isCellular(), recovering = wasRecovering))
                }
            }

            override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {
                val track = receiver?.track()
                cr("remote_track")
                if (track is VideoTrack) {
                    remoteVideoTrack = track
                    track.addSink(remoteRenderer)
                    try { track.addSink(peerFrame) } catch (_: Exception) {}
                    handler.onRemoteTrack()
                }
            }
        })

        if (initiator) {
            peerConnection?.createDataChannel("liqa-chat", DataChannel.Init().apply { ordered = true })?.let { attachChannel(it) }
        }

        cr("pc_created")
        val streamId = "liqa_stream"
        localVideoTrack?.let { videoSender = peerConnection?.addTrack(it, listOf(streamId)) }
        localAudioTrack?.let { peerConnection?.addTrack(it, listOf(streamId)) }
    }

    private val reconnect = ReconnectPolicy()
    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
    @Volatile private var wasRecovering = false
    private val restartRunnable = Runnable { restartIce() }

    /**
     * Ask ICE to try again with fresh credentials: this re-offers to the peer, which is the only
     * thing that saves a call after the phone switches networks.
     */
    /** True when the active network is mobile data, which is where the bitrate ceiling matters. */
    private fun isCellular(): Boolean = try {
        val cm = context.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        val caps = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        caps?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR) == true &&
            caps?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) != true
    } catch (_: Throwable) { false }

    private fun restartIce() {
        val pc = peerConnection ?: return
        cr("ice_restart")
        try {
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                pc.restartIce()
            } else {
                val constraints = MediaConstraints().apply {
                    mandatory.add(MediaConstraints.KeyValuePair("IceRestart", "true"))
                }
                pc.createOffer(object : SimpleSdpObserver() {
                    override fun onCreateSuccess(sdp: SessionDescription) {
                        pc.setLocalDescription(SimpleSdpObserver(), sdp)
                        handler.onLocalSdp(sdp)
                    }
                }, constraints)
            }
        } catch (t: Throwable) {
            cr("ice_restart_throw")
            handler.onConnectionFailed()
        }
    }

    fun createOffer() {
        val pc = peerConnection ?: return
        cr("offer_begin")
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "true"))
        }
        pc.createOffer(object : SimpleSdpObserver() {
            override fun onCreateSuccess(sdp: SessionDescription) {
                pc.setLocalDescription(SimpleSdpObserver(), sdp)
                handler.onLocalSdp(sdp)
            }
        }, constraints)
    }

    fun createAnswer() {
        val pc = peerConnection ?: return
        cr("answer_begin")
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "true"))
        }
        pc.createAnswer(object : SimpleSdpObserver() {
            override fun onCreateSuccess(sdp: SessionDescription) {
                pc.setLocalDescription(SimpleSdpObserver(), sdp)
                handler.onLocalSdp(sdp)
            }
        }, constraints)
    }

    fun setRemoteDescription(sdp: SessionDescription) {
        val pc = peerConnection ?: return
        pc.setRemoteDescription(object : SimpleSdpObserver() {
            override fun onSetSuccess() {
                remoteDescriptionSet = true
                synchronized(pendingCandidates) {
                    pendingCandidates.forEach { pc.addIceCandidate(it) }
                    pendingCandidates.clear()
                }
                if (sdp.type == SessionDescription.Type.OFFER) {
                    createAnswer()
                }
            }
        }, sdp)
    }

    fun addRemoteIceCandidate(candidate: IceCandidate) {
        val pc = peerConnection ?: return
        if (remoteDescriptionSet) {
            pc.addIceCandidate(candidate)
        } else {
            synchronized(pendingCandidates) { pendingCandidates.add(candidate) }
        }
    }

    private fun attachChannel(ch: DataChannel) {
        dataChannel = ch
        ch.registerObserver(object : DataChannel.Observer {
            override fun onBufferedAmountChange(previousAmount: Long) {}
            override fun onStateChange() { handler.onDataOpen(ch.state() == DataChannel.State.OPEN) }
            override fun onMessage(buffer: DataChannel.Buffer) {
                if (buffer.binary) return
                val bytes = ByteArray(buffer.data.remaining().coerceAtMost(4096))
                buffer.data.get(bytes)
                handler.onDataMessage(String(bytes, Charsets.UTF_8))
            }
        })
    }

    /** False when the channel is not open (nothing is queued or stored). */
    fun sendData(text: String): Boolean {
        val ch = dataChannel ?: return false
        if (ch.state() != DataChannel.State.OPEN) return false
        return ch.send(DataChannel.Buffer(java.nio.ByteBuffer.wrap(text.toByteArray(Charsets.UTF_8)), false))
    }

    var camEnabled = true
        private set

    fun setCameraEnabled(enabled: Boolean) {
        camEnabled = enabled
        localVideoTrack?.setEnabled(enabled)
    }

    fun setMicEnabled(enabled: Boolean) {
        micEnabled = enabled
        localAudioTrack?.setEnabled(enabled)
    }

    /**
     * Apply a capture size and a bitrate ceiling for the current network. Capture format is what
     * this wrapper can change reliably; the ceiling rides along for senders that accept it.
     */
    fun applyQuality(p: VideoQuality.Profile) {
        if (currentQuality == p) return
        currentQuality = p
        cr("quality_" + p.label)
        try {
            (videoCapturer as? CameraVideoCapturer)?.changeCaptureFormat(p.width, p.height, p.fps)
        } catch (_: Throwable) { /* the capturer may not be started yet; the next call retries */ }
        try {
            val sender = videoSender ?: return
            val params = sender.parameters
            if (params.encodings.isNotEmpty()) {
                params.encodings.forEach { it.maxBitrateBps = p.maxBitrateBps }
                sender.parameters = params
            }
        } catch (_: Throwable) { /* not all builds expose encoding parameters */ }
    }

    private var currentQuality: VideoQuality.Profile? = null

    fun switchCamera() {
        (videoCapturer as? CameraVideoCapturer)?.switchCamera(null)
    }

    fun handleSignalJson(data: JSONObject) {
        when (data.optString("kind")) {
            "sdp" -> {
                val type = if (data.optString("type") == "offer")
                    SessionDescription.Type.OFFER else SessionDescription.Type.ANSWER
                setRemoteDescription(SessionDescription(type, data.getString("sdp")))
            }
            "ice" -> {
                addRemoteIceCandidate(
                    IceCandidate(
                        data.optString("sdpMid"),
                        data.optInt("sdpMLineIndex"),
                        data.optString("candidate")
                    )
                )
            }
        }
    }

    @Synchronized
    private fun closePeerConnectionOnly() {
        remoteDescriptionSet = false
        synchronized(pendingCandidates) { pendingCandidates.clear() }
        remoteVideoTrack = null
        try { dataChannel?.unregisterObserver(); dataChannel?.close(); dataChannel?.dispose() } catch (_: Exception) {}
        dataChannel = null
        try {
            peerConnection?.close()
            peerConnection?.dispose()
        } catch (_: Exception) {
        }
        peerConnection = null
    }

    @Synchronized
    fun close() {
        cr("close_begin")
        closePeerConnectionOnly()
        try {
            videoCapturer?.stopCapture()
            videoCapturer?.dispose()
        } catch (_: Exception) {
        }
        videoCapturer = null
        localVideoTrack?.dispose(); localVideoTrack = null
        localAudioTrack?.dispose(); localAudioTrack = null
        audioSource?.dispose(); audioSource = null
        videoSource?.dispose(); videoSource = null
        surfaceTextureHelper?.dispose(); surfaceTextureHelper = null
        factory?.dispose(); factory = null
        cr("call_closed")
    }

    open class SimpleSdpObserver : SdpObserver {
        override fun onCreateSuccess(sdp: SessionDescription) {}
        override fun onSetSuccess() {}
        override fun onCreateFailure(error: String?) {}
        override fun onSetFailure(error: String?) {}
    }
}

/** Encodes an outgoing SDP as signaling JSON. */
fun sdpToJson(sdp: SessionDescription): JSONObject =
    JSONObject()
        .put("kind", "sdp")
        .put("type", sdp.type.canonicalForm())
        .put("sdp", sdp.description)

fun candidateToJson(candidate: IceCandidate): JSONObject =
    JSONObject()
        .put("kind", "ice")
        .put("sdpMid", candidate.sdpMid)
        .put("sdpMLineIndex", candidate.sdpMLineIndex)
        .put("candidate", candidate.sdp)


/** Only VP8 in software: one codec on both sides, no MediaCodec, no VP9/AV1 paths. */
class Vp8OnlyEncoderFactory : org.webrtc.VideoEncoderFactory {
    private val d = org.webrtc.SoftwareVideoEncoderFactory()
    override fun createEncoder(info: org.webrtc.VideoCodecInfo): org.webrtc.VideoEncoder? =
        if (info.name.equals("VP8", true)) d.createEncoder(info) else null
    override fun getSupportedCodecs(): Array<org.webrtc.VideoCodecInfo> =
        d.supportedCodecs.filter { it.name.equals("VP8", true) }.toTypedArray()
}

class Vp8OnlyDecoderFactory : org.webrtc.VideoDecoderFactory {
    private val d = org.webrtc.SoftwareVideoDecoderFactory()
    override fun createDecoder(info: org.webrtc.VideoCodecInfo): org.webrtc.VideoDecoder? =
        if (info.name.equals("VP8", true)) d.createDecoder(info) else null
    override fun getSupportedCodecs(): Array<org.webrtc.VideoCodecInfo> =
        d.supportedCodecs.filter { it.name.equals("VP8", true) }.toTypedArray()
}
