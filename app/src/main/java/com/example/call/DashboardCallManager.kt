package com.example.call

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.data.firebase.CallParticipant
import com.example.data.firebase.CallSignal
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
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
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

class DashboardCallManager(
    context: Context,
    private val myUid: String,
    private val onSendSignal: (toUid: String, signalType: String, payload: String, sessionTs: Long) -> Unit,
    private val onConsumeSignal: (signalId: String) -> Unit
) {
    private val appContext = context.applicationContext
    private val managerScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    companion object {
        private const val TAG = "DashboardCallMgr"
        const val MAX_ROOM_PARTICIPANTS = 50
        private const val MAX_LIVE_PEER_CONNECTIONS = 16
        private val factoryInitialized = AtomicBoolean(false)
    }

    private var eglBase: EglBase? = null
    private var peerConnectionFactory: PeerConnectionFactory? = null
    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private var videoSource: VideoSource? = null
    private var videoCapturer: CameraVideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null
    private var isFrontCamera = true
    private var activeSessionTs: Long = 0L

    private val peerConnections = ConcurrentHashMap<String, PeerConnection>()
    private val pendingRemoteIce = ConcurrentHashMap<String, MutableList<IceCandidate>>()
    private val remoteDescSet = ConcurrentHashMap<String, Boolean>()
    private val processedSignalIds = ConcurrentHashMap.newKeySet<String>()

    private val _eglContext = MutableStateFlow<EglBase.Context?>(null)
    val eglContext: StateFlow<EglBase.Context?> = _eglContext.asStateFlow()

    private val _localVideoTrack = MutableStateFlow<VideoTrack?>(null)
    val localVideoTrack: StateFlow<VideoTrack?> = _localVideoTrack.asStateFlow()

    private val _remoteVideoTracks = MutableStateFlow<Map<String, VideoTrack>>(emptyMap())
    val remoteVideoTracks: StateFlow<Map<String, VideoTrack>> = _remoteVideoTracks.asStateFlow()

    private val _isSpeakerOn = MutableStateFlow(true)
    val isSpeakerOn: StateFlow<Boolean> = _isSpeakerOn.asStateFlow()

    private val _isMicMuted = MutableStateFlow(false)
    val isMicMuted: StateFlow<Boolean> = _isMicMuted.asStateFlow()

    private val _isVideoOn = MutableStateFlow(false)
    val isVideoOn: StateFlow<Boolean> = _isVideoOn.asStateFlow()

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val iceServers = listOf(
        PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
        PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer(),
        PeerConnection.IceServer.builder("stun:stun2.l.google.com:19302").createIceServer()
    )

    fun startSession(
        sessionTs: Long,
        enableVideoInitially: Boolean
    ) {
        if (_isRunning.value) {
            setSpeakerphone(enableVideoInitially)
            if (enableVideoInitially && !_isVideoOn.value) {
                setVideoEnabled(true)
            }
            return
        }

        activeSessionTs = sessionTs
        processedSignalIds.clear()
        _isMicMuted.value = false
        _isSpeakerOn.value = enableVideoInitially
        _isRunning.value = true

        configureAudioRouting(speakerOn = enableVideoInitially)

        try {
            if (factoryInitialized.compareAndSet(false, true)) {
                val initOptions = PeerConnectionFactory.InitializationOptions.builder(appContext)
                    .setEnableInternalTracer(false)
                    .createInitializationOptions()
                PeerConnectionFactory.initialize(initOptions)
            }

            val egl = EglBase.create()
            eglBase = egl
            _eglContext.value = egl.eglBaseContext

            val factory = PeerConnectionFactory.builder()
                .setOptions(PeerConnectionFactory.Options())
                .setVideoEncoderFactory(DefaultVideoEncoderFactory(egl.eglBaseContext, true, true))
                .setVideoDecoderFactory(DefaultVideoDecoderFactory(egl.eglBaseContext))
                .createPeerConnectionFactory()
            peerConnectionFactory = factory

            if (hasPermission(Manifest.permission.RECORD_AUDIO)) {
                val source = factory.createAudioSource(MediaConstraints())
                audioSource = source
                localAudioTrack = factory.createAudioTrack("honorables_audio_$myUid", source).apply {
                    setEnabled(true)
                }
            }

            if (enableVideoInitially && hasPermission(Manifest.permission.CAMERA)) {
                startLocalCameraInternal()
            } else {
                _isVideoOn.value = false
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize WebRTC media session cleanly", e)
        }
    }

    fun setMicMuted(muted: Boolean) {
        _isMicMuted.value = muted
        runCatching { localAudioTrack?.setEnabled(!muted) }
    }

    fun setVideoEnabled(enabled: Boolean) {
        if (!enabled) {
            _isVideoOn.value = false
            runCatching {
                _localVideoTrack.value?.setEnabled(false)
                videoCapturer?.stopCapture()
            }
            return
        }

        if (!hasPermission(Manifest.permission.CAMERA)) {
            _isVideoOn.value = false
            return
        }

        val existingTrack = _localVideoTrack.value
        if (existingTrack != null && videoCapturer != null) {
            runCatching {
                videoCapturer?.startCapture(640, 480, 24)
                existingTrack.setEnabled(true)
                _isVideoOn.value = true
            }.onFailure {
                Log.w(TAG, "Could not restart local camera", it)
            }
        } else {
            startLocalCameraInternal()
            attachLocalVideoToExistingPeers()
        }
    }

    fun switchCamera() {
        val capturer = videoCapturer ?: return
        runCatching {
            capturer.switchCamera(object : CameraVideoCapturer.CameraSwitchHandler {
                override fun onCameraSwitchDone(isFront: Boolean) {
                    isFrontCamera = isFront
                }

                override fun onCameraSwitchError(errorDescription: String?) {
                    Log.w(TAG, "Camera switch error: $errorDescription")
                }
            })
        }
    }

    fun setSpeakerphone(enabled: Boolean) {
        _isSpeakerOn.value = enabled
        configureAudioRouting(enabled)
    }

    fun syncParticipants(participants: List<CallParticipant>) {
        if (!_isRunning.value || peerConnectionFactory == null) return

        val otherPeers = participants
            .asSequence()
            .filter { it.userId.isNotBlank() && it.userId != myUid }
            .sortedByDescending { it.videoEnabled }
            .take(MAX_LIVE_PEER_CONNECTIONS)
            .map { it.userId }
            .toSet()

        val stalePeers = peerConnections.keys.filter { it !in otherPeers }
        stalePeers.forEach { removePeer(it) }

        otherPeers.forEach { peerUid ->
            if (!peerConnections.containsKey(peerUid)) {
                val pc = createPeerConnection(peerUid) ?: return@forEach
                if (myUid < peerUid) {
                    createAndSendOffer(peerUid, pc)
                }
            }
        }
    }

    fun handleIncomingSignals(signals: List<CallSignal>) {
        if (!_isRunning.value || peerConnectionFactory == null) return

        signals.forEach { signal ->
            if (signal.id.isBlank() || !processedSignalIds.add(signal.id)) return@forEach
            if (signal.toUid != myUid || signal.fromUid == myUid) {
                onConsumeSignal(signal.id)
                return@forEach
            }
            if (activeSessionTs > 0L && signal.callSessionTs > 0L &&
                kotlin.math.abs(signal.callSessionTs - activeSessionTs) > 3_600_000L
            ) {
                onConsumeSignal(signal.id)
                return@forEach
            }

            val peerUid = signal.fromUid
            when (signal.signalType) {
                "OFFER" -> handleOffer(peerUid, signal.payload)
                "ANSWER" -> handleAnswer(peerUid, signal.payload)
                "CANDIDATE" -> handleRemoteIce(peerUid, signal.payload)
            }
            onConsumeSignal(signal.id)
        }
    }

    fun stopSession() {
        _isRunning.value = false
        _isVideoOn.value = false
        _localVideoTrack.value = null
        _remoteVideoTracks.value = emptyMap()

        peerConnections.keys.toList().forEach { removePeer(it) }
        peerConnections.clear()
        pendingRemoteIce.clear()
        remoteDescSet.clear()
        processedSignalIds.clear()

        runCatching { videoCapturer?.stopCapture() }
        runCatching { videoCapturer?.dispose() }
        videoCapturer = null

        runCatching { videoSource?.dispose() }
        videoSource = null

        runCatching { surfaceTextureHelper?.dispose() }
        surfaceTextureHelper = null

        runCatching { localAudioTrack?.dispose() }
        localAudioTrack = null

        runCatching { audioSource?.dispose() }
        audioSource = null

        runCatching { peerConnectionFactory?.dispose() }
        peerConnectionFactory = null

        _eglContext.value = null
        runCatching { eglBase?.release() }
        eglBase = null

        runCatching {
            val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            audioManager?.mode = AudioManager.MODE_NORMAL
            @Suppress("DEPRECATION")
            audioManager?.isSpeakerphoneOn = false
        }
    }

    private fun startLocalCameraInternal() {
        val factory = peerConnectionFactory ?: return
        val egl = eglBase ?: return
        runCatching {
            val capturer = createCameraCapturer() ?: return
            val textureHelper = SurfaceTextureHelper.create("WebRtcCaptureThread", egl.eglBaseContext)
            val source = factory.createVideoSource(capturer.isScreencast)
            capturer.initialize(textureHelper, appContext, source.capturerObserver)
            capturer.startCapture(640, 480, 24)
            val track = factory.createVideoTrack("honorables_video_$myUid", source).apply {
                setEnabled(true)
            }
            videoCapturer = capturer
            surfaceTextureHelper = textureHelper
            videoSource = source
            _localVideoTrack.value = track
            _isVideoOn.value = true
        }.onFailure { error ->
            Log.w(TAG, "Unable to start local camera", error)
            _isVideoOn.value = false
        }
    }

    private fun attachLocalVideoToExistingPeers() {
        val track = _localVideoTrack.value ?: return
        val streamIds = listOf("honorables_stream")
        peerConnections.forEach { (peerUid, pc) ->
            runCatching {
                pc.addTrack(track, streamIds)
                if (myUid < peerUid) {
                    createAndSendOffer(peerUid, pc)
                }
            }
        }
    }

    private fun createCameraCapturer(): CameraVideoCapturer? {
        val enumerator = Camera2Enumerator(appContext)
        val devices = enumerator.deviceNames
        val preferred = devices.firstOrNull { enumerator.isFrontFacing(it) }
            ?: devices.firstOrNull { enumerator.isBackFacing(it) }
            ?: return null
        isFrontCamera = enumerator.isFrontFacing(preferred)
        return enumerator.createCapturer(preferred, null)
    }

    private fun createPeerConnection(peerUid: String): PeerConnection? {
        val factory = peerConnectionFactory ?: return null
        val config = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }

        val pc = factory.createPeerConnection(
            config,
            object : PeerConnection.Observer {
                override fun onSignalingChange(newState: PeerConnection.SignalingState?) {}

                override fun onIceConnectionChange(newState: PeerConnection.IceConnectionState?) {
                    if (newState == PeerConnection.IceConnectionState.FAILED ||
                        newState == PeerConnection.IceConnectionState.CLOSED
                    ) {
                        managerScope.launch {
                            _remoteVideoTracks.value = _remoteVideoTracks.value - peerUid
                        }
                    }
                }

                override fun onIceConnectionReceivingChange(receiving: Boolean) {}

                override fun onIceGatheringChange(newState: PeerConnection.IceGatheringState?) {}

                override fun onIceCandidate(candidate: IceCandidate?) {
                    if (candidate == null) return
                    val json = JSONObject().apply {
                        put("sdpMid", candidate.sdpMid ?: "")
                        put("sdpMLineIndex", candidate.sdpMLineIndex)
                        put("sdp", candidate.sdp)
                    }.toString()
                    onSendSignal(peerUid, "CANDIDATE", json, activeSessionTs)
                }

                override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}

                override fun onAddStream(stream: MediaStream?) {}

                override fun onRemoveStream(stream: MediaStream?) {}

                override fun onDataChannel(dataChannel: DataChannel?) {}

                override fun onRenegotiationNeeded() {}

                override fun onTrack(transceiver: RtpTransceiver?) {
                    val track = transceiver?.receiver?.track()
                    if (track is VideoTrack) {
                        managerScope.launch {
                            _remoteVideoTracks.value = _remoteVideoTracks.value + (peerUid to track)
                        }
                    }
                }
            }
        ) ?: return null

        val streamIds = listOf("honorables_stream")
        localAudioTrack?.let { pc.addTrack(it, streamIds) }
        _localVideoTrack.value?.let { pc.addTrack(it, streamIds) }

        peerConnections[peerUid] = pc
        return pc
    }

    private fun createAndSendOffer(peerUid: String, pc: PeerConnection) {
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "true"))
        }
        pc.createOffer(
            object : SimpleSdpObserver("createOffer:$peerUid") {
                override fun onCreateSuccess(sdp: SessionDescription?) {
                    if (sdp == null) return
                    pc.setLocalDescription(SimpleSdpObserver("setLocalOffer:$peerUid"), sdp)
                    onSendSignal(peerUid, "OFFER", sdp.description, activeSessionTs)
                }
            },
            constraints
        )
    }

    private fun handleOffer(peerUid: String, sdpText: String) {
        val pc = peerConnections[peerUid] ?: createPeerConnection(peerUid) ?: return
        val remoteOffer = SessionDescription(SessionDescription.Type.OFFER, sdpText)
        pc.setRemoteDescription(
            object : SimpleSdpObserver("setRemoteOffer:$peerUid") {
                override fun onSetSuccess() {
                    remoteDescSet[peerUid] = true
                    drainPendingIce(peerUid, pc)
                    val constraints = MediaConstraints().apply {
                        mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                        mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "true"))
                    }
                    pc.createAnswer(
                        object : SimpleSdpObserver("createAnswer:$peerUid") {
                            override fun onCreateSuccess(answerSdp: SessionDescription?) {
                                if (answerSdp == null) return
                                pc.setLocalDescription(SimpleSdpObserver("setLocalAnswer:$peerUid"), answerSdp)
                                onSendSignal(peerUid, "ANSWER", answerSdp.description, activeSessionTs)
                            }
                        },
                        constraints
                    )
                }
            },
            remoteOffer
        )
    }

    private fun handleAnswer(peerUid: String, sdpText: String) {
        val pc = peerConnections[peerUid] ?: return
        val remoteAnswer = SessionDescription(SessionDescription.Type.ANSWER, sdpText)
        pc.setRemoteDescription(
            object : SimpleSdpObserver("setRemoteAnswer:$peerUid") {
                override fun onSetSuccess() {
                    remoteDescSet[peerUid] = true
                    drainPendingIce(peerUid, pc)
                }
            },
            remoteAnswer
        )
    }

    private fun handleRemoteIce(peerUid: String, payloadJson: String) {
        runCatching {
            val json = JSONObject(payloadJson)
            val candidate = IceCandidate(
                json.optString("sdpMid", ""),
                json.optInt("sdpMLineIndex", 0),
                json.getString("sdp")
            )
            val pc = peerConnections[peerUid]
            if (pc != null && remoteDescSet[peerUid] == true) {
                pc.addIceCandidate(candidate)
            } else {
                pendingRemoteIce.getOrPut(peerUid) { mutableListOf() }.add(candidate)
            }
        }
    }

    private fun drainPendingIce(peerUid: String, pc: PeerConnection) {
        val list = pendingRemoteIce.remove(peerUid) ?: return
        list.forEach { candidate ->
            runCatching { pc.addIceCandidate(candidate) }
        }
    }

    private fun removePeer(peerUid: String) {
        peerConnections.remove(peerUid)?.let { pc ->
            runCatching { pc.close() }
            runCatching { pc.dispose() }
        }
        pendingRemoteIce.remove(peerUid)
        remoteDescSet.remove(peerUid)
        _remoteVideoTracks.value = _remoteVideoTracks.value - peerUid
    }

    private fun configureAudioRouting(speakerOn: Boolean) {
        runCatching {
            val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            @Suppress("DEPRECATION")
            audioManager.isSpeakerphoneOn = speakerOn
        }
    }

    private fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(appContext, permission) == PackageManager.PERMISSION_GRANTED

    private open class SimpleSdpObserver(private val label: String) : SdpObserver {
        override fun onCreateSuccess(sdp: SessionDescription?) {}
        override fun onSetSuccess() {}
        override fun onCreateFailure(error: String?) {
            Log.w(TAG, "$label onCreateFailure: $error")
        }

        override fun onSetFailure(error: String?) {
            Log.w(TAG, "$label onSetFailure: $error")
        }
    }
}
