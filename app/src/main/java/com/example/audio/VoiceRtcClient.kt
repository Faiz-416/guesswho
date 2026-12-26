package com.example.audio

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.example.model.AudioOutputDevice
import com.example.model.OnlineRoom
import com.example.model.RtcSignal
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.DataChannel
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.MediaStreamTrack
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.RtpSender
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.audio.JavaAudioDeviceModule
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs

class VoiceRtcClient(
    private val context: Context,
    private val feedbackHelper: GameFeedbackHelper,
    private val guestSessionId: String,
    private val onSendSignal: (room: OnlineRoom, type: String, sdp: String, sdpMid: String, sdpMLineIndex: Int) -> Unit,
    private val onLocalSpeakingChanged: (Boolean) -> Unit,
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val rtcExecutor = Executors.newSingleThreadExecutor()

    private var audioDeviceModule: JavaAudioDeviceModule? = null
    private var peerConnectionFactory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var localAudioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private var localAudioSender: RtpSender? = null
    private var remoteAudioTrack: AudioTrack? = null

    private var activeRoom: OnlineRoom? = null
    private var activeRoomCode: String? = null
    private var isHost: Boolean = false
    private var localMuted: Boolean = false
    private var hasMicPermission: Boolean = false
    private var currentOutputDevice: AudioOutputDevice = AudioOutputDevice.SPEAKER
    private var lastSpeakingEmitMs: Long = 0L
    private var lastSpeakingState: Boolean = false

    private val seenSignalIds = HashSet<String>()
    private val loggedRemoteTrackIds = HashSet<String>()
    private val pendingRemoteCandidates = ArrayList<IceCandidate>()
    private var hasRemoteDescription = false
    private var isNegotiating = false
    private var initialOfferSent = false

    private val _audioBlockedNeedsTap = MutableStateFlow(false)
    val audioBlockedNeedsTap: StateFlow<Boolean> = _audioBlockedNeedsTap.asStateFlow()

    fun startOrUpdate(
        room: OnlineRoom,
        hasMicPermission: Boolean,
        localMuted: Boolean,
        outputDevice: AudioOutputDevice,
    ) {
        val prevCode = activeRoomCode
        val prevHasMic = this.hasMicPermission
        this.activeRoom = room
        this.localMuted = localMuted
        this.currentOutputDevice = outputDevice

        if (prevCode != room.roomCode) {
            rtcExecutor.execute {
                disposeSessionLocked()
                startSessionLocked(room, hasMicPermission, localMuted, outputDevice)
            }
        } else {
            rtcExecutor.execute {
                this.localAudioTrack?.setEnabled(!localMuted && hasMicPermission)
                if (localMuted || !hasMicPermission) {
                    emitLocalSpeakingIfNeeded(false, force = true)
                }
                val pc = peerConnection
                if (!prevHasMic && hasMicPermission && this.localAudioTrack == null) {
                    attachLocalMicAndRenegotiateLocked()
                } else if (
                    pc != null &&
                    isHost &&
                    !initialOfferSent &&
                    !isNegotiating &&
                    !hasRemoteDescription &&
                    hasBothPeers(room)
                ) {
                    createAndSendOfferLocked(pc)
                }
            }
            applyOutputDevice(outputDevice)
        }
    }

    fun setLocalMuted(muted: Boolean) {
        this.localMuted = muted
        rtcExecutor.execute {
            // Only mute/unmute local mic track; NEVER mute remote audio track or speaker output.
            localAudioTrack?.setEnabled(!muted && hasMicPermission)
            remoteAudioTrack?.setEnabled(true)
            remoteAudioTrack?.setVolume(1.0)
            audioDeviceModule?.setSpeakerMute(false)
            if (muted) {
                emitLocalSpeakingIfNeeded(false, force = true)
            }
        }
        if (!muted) {
            unlockAudioFromUserGesture(currentOutputDevice)
        }
    }

    fun applyOutputDevice(outputDevice: AudioOutputDevice) {
        this.currentOutputDevice = outputDevice
        mainHandler.post {
            val unlocked = feedbackHelper.enterCommunicationMode(outputDevice)
            _audioBlockedNeedsTap.value = !unlocked
            rtcExecutor.execute {
                remoteAudioTrack?.setEnabled(true)
                remoteAudioTrack?.setVolume(1.0)
                audioDeviceModule?.setSpeakerMute(false)
            }
        }
    }

    fun unlockAudioFromUserGesture(outputDevice: AudioOutputDevice = currentOutputDevice) {
        this.currentOutputDevice = outputDevice
        mainHandler.post {
            val unlocked = feedbackHelper.enterCommunicationMode(outputDevice)
            _audioBlockedNeedsTap.value = !unlocked
            rtcExecutor.execute {
                remoteAudioTrack?.let { track ->
                    track.setEnabled(true)
                    track.setVolume(1.0)
                }
                audioDeviceModule?.setSpeakerMute(false)
            }
        }
    }

    fun processSignals(signals: List<RtcSignal>) {
        if (signals.isEmpty()) return
        rtcExecutor.execute {
            val pc = peerConnection ?: return@execute
            for (signal in signals) {
                if (signal.senderUid == guestSessionId) continue
                if (signal.roomCode != activeRoomCode) continue
                if (!seenSignalIds.add(signal.id)) continue

                when (signal.type) {
                    TYPE_OFFER -> handleRemoteOfferLocked(pc, signal.sdp)
                    TYPE_ANSWER -> handleRemoteAnswerLocked(pc, signal.sdp)
                    TYPE_CANDIDATE -> handleRemoteCandidateLocked(pc, signal)
                }
            }
        }
    }

    fun stop() {
        rtcExecutor.execute {
            disposeSessionLocked()
        }
        mainHandler.post {
            feedbackHelper.exitCommunicationMode()
            _audioBlockedNeedsTap.value = false
        }
    }

    fun release() {
        stop()
        rtcExecutor.shutdown()
    }

    private fun startSessionLocked(
        room: OnlineRoom,
        hasMic: Boolean,
        muted: Boolean,
        outputDevice: AudioOutputDevice,
    ) {
        ensureFactoryInitializedLocked()
        val factory = peerConnectionFactory ?: return

        activeRoom = room
        activeRoomCode = room.roomCode
        isHost = (guestSessionId == room.p1Uid)
        hasMicPermission = hasMic
        localMuted = muted
        currentOutputDevice = outputDevice
        seenSignalIds.clear()
        loggedRemoteTrackIds.clear()
        pendingRemoteCandidates.clear()
        hasRemoteDescription = false
        isNegotiating = false
        initialOfferSent = false

        mainHandler.post {
            val unlocked = feedbackHelper.enterCommunicationMode(outputDevice)
            _audioBlockedNeedsTap.value = !unlocked
        }

        val iceServers = buildIceServers()
        val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }

        val pc = factory.createPeerConnection(
            rtcConfig,
            object : PeerConnection.Observer {
                override fun onSignalingChange(newState: PeerConnection.SignalingState?) {
                    Log.d(TAG, "onSignalingChange: $newState")
                }

                override fun onIceConnectionChange(newState: PeerConnection.IceConnectionState?) {
                    Log.d(TAG, "onIceConnectionChange: $newState")
                    if (newState == PeerConnection.IceConnectionState.CONNECTED ||
                        newState == PeerConnection.IceConnectionState.COMPLETED
                    ) {
                        rtcExecutor.execute {
                            remoteAudioTrack?.let {
                                it.setEnabled(true)
                                it.setVolume(1.0)
                            }
                            audioDeviceModule?.setSpeakerMute(false)
                        }
                        applyOutputDevice(currentOutputDevice)
                    }
                }

                override fun onIceConnectionReceivingChange(receiving: Boolean) {
                    Log.d(TAG, "onIceConnectionReceivingChange: $receiving")
                }

                override fun onIceGatheringChange(newState: PeerConnection.IceGatheringState?) {
                    Log.d(TAG, "onIceGatheringChange: $newState")
                }

                override fun onIceCandidate(candidate: IceCandidate?) {
                    val roomSnapshot = activeRoom ?: return
                    val ice = candidate ?: return
                    onSendSignal(
                        roomSnapshot,
                        TYPE_CANDIDATE,
                        ice.sdp,
                        ice.sdpMid ?: "",
                        ice.sdpMLineIndex,
                    )
                }

                override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}

                override fun onAddStream(stream: MediaStream?) {
                    val audio = stream?.audioTracks?.firstOrNull() ?: return
                    rtcExecutor.execute {
                        activateRemoteAudioTrackLocked(audio, stream.id ?: "remote_stream")
                    }
                }

                override fun onRemoveStream(stream: MediaStream?) {}

                override fun onDataChannel(dataChannel: DataChannel?) {}

                override fun onRenegotiationNeeded() {}

                override fun onAddTrack(
                    receiver: RtpReceiver?,
                    mediaStreams: Array<out MediaStream>?,
                ) {
                    val audio = receiver?.track() as? AudioTrack ?: return
                    val streamId = mediaStreams?.firstOrNull()?.id ?: "remote_stream"
                    rtcExecutor.execute {
                        activateRemoteAudioTrackLocked(audio, streamId)
                    }
                }

                override fun onTrack(transceiver: RtpTransceiver?) {
                    val audio = transceiver?.receiver?.track() as? AudioTrack ?: return
                    rtcExecutor.execute {
                        activateRemoteAudioTrackLocked(audio, "remote_transceiver")
                    }
                }
            },
        ) ?: return

        peerConnection = pc
        audioDeviceModule?.setSpeakerMute(false)

        if (hasMic) {
            attachLocalMicTrackLocked(pc, muted)
        } else {
            pc.addTransceiver(
                MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO,
                RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.RECV_ONLY),
            )
        }

        if (isHost && hasBothPeers(room)) {
            createAndSendOfferLocked(pc)
        }
    }

    private fun hasBothPeers(room: OnlineRoom): Boolean =
        room.p1Uid.isNotBlank() && !room.p2Uid.isNullOrBlank()

    private fun buildIceServers(): List<PeerConnection.IceServer> {
        return listOf(
            PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer(),
            // Add a TURN relay server here if symmetric NAT / mobile carrier networks block direct P2P UDP:
            // PeerConnection.IceServer.builder("turn:your-turn-server.example.com:3478?transport=udp")
            //     .setUsername("turn-user")
            //     .setPassword("turn-password")
            //     .createIceServer(),
        )
    }

    private fun attachLocalMicTrackLocked(pc: PeerConnection, muted: Boolean) {
        val factory = peerConnectionFactory ?: return
        val constraints = MediaConstraints()
        val source = factory.createAudioSource(constraints)
        val track = factory.createAudioTrack("ARDAMSa0", source).apply {
            setEnabled(!muted)
            setVolume(1.0)
        }
        localAudioSource = source
        localAudioTrack = track
        localAudioSender = pc.addTrack(track, listOf("ARDAMS"))
    }

    private fun attachLocalMicAndRenegotiateLocked() {
        val pc = peerConnection ?: return
        val factory = peerConnectionFactory ?: return
        hasMicPermission = true
        val constraints = MediaConstraints()
        val source = factory.createAudioSource(constraints)
        val track = factory.createAudioTrack("ARDAMSa0", source).apply {
            setEnabled(!localMuted)
            setVolume(1.0)
        }
        localAudioSource = source
        localAudioTrack = track

        val existingAudioSender = pc.senders.firstOrNull { it.track()?.kind() == "audio" }
        val recvOnlyTransceiver = pc.transceivers.firstOrNull {
            it.mediaType == MediaStreamTrack.MediaType.MEDIA_TYPE_AUDIO
        }
        if (existingAudioSender != null) {
            existingAudioSender.setTrack(track, true)
            localAudioSender = existingAudioSender
        } else if (recvOnlyTransceiver != null) {
            recvOnlyTransceiver.direction = RtpTransceiver.RtpTransceiverDirection.SEND_RECV
            recvOnlyTransceiver.sender.setTrack(track, true)
            localAudioSender = recvOnlyTransceiver.sender
        } else {
            localAudioSender = pc.addTrack(track, listOf("ARDAMS"))
        }
        createAndSendOfferLocked(pc)
    }

    private fun createAndSendOfferLocked(pc: PeerConnection) {
        val roomSnapshot = activeRoom ?: return
        if (!hasBothPeers(roomSnapshot)) {
            Log.d(TAG, "Deferring offer until both peers join room ${roomSnapshot.roomCode}")
            return
        }
        if (isNegotiating) {
            Log.d(TAG, "Skipping createAndSendOfferLocked: negotiation already in progress")
            return
        }
        isNegotiating = true
        val mediaConstraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "false"))
        }
        pc.createOffer(
            object : SimpleSdpObserver("createOffer") {
                override fun onCreateSuccess(sdp: SessionDescription?) {
                    val offer = sdp ?: run {
                        rtcExecutor.execute { isNegotiating = false }
                        return
                    }
                    rtcExecutor.execute {
                        val activePc = peerConnection ?: run {
                            isNegotiating = false
                            return@execute
                        }
                        activePc.setLocalDescription(
                            object : SimpleSdpObserver("setLocalOffer") {
                                override fun onSetSuccess() {
                                    rtcExecutor.execute {
                                        isNegotiating = false
                                        initialOfferSent = true
                                    }
                                    onSendSignal(roomSnapshot, TYPE_OFFER, offer.description, "", 0)
                                }

                                override fun onSetFailure(error: String?) {
                                    super.onSetFailure(error)
                                    rtcExecutor.execute { isNegotiating = false }
                                }
                            },
                            offer,
                        )
                    }
                }

                override fun onCreateFailure(error: String?) {
                    super.onCreateFailure(error)
                    rtcExecutor.execute { isNegotiating = false }
                }
            },
            mediaConstraints,
        )
    }

    private fun handleRemoteOfferLocked(pc: PeerConnection, sdpText: String) {
        val roomSnapshot = activeRoom ?: return
        val signalingState = pc.signalingState()
        if (signalingState == PeerConnection.SignalingState.HAVE_LOCAL_OFFER) {
            if (isHost) {
                // Host is impolite peer in glare: keep local offer and ignore colliding remote offer
                Log.d(TAG, "Ignoring incoming offer during glare as host")
                return
            }
            Log.d(TAG, "Polite guest rolling back local offer to accept remote offer")
            pc.setLocalDescription(
                object : SimpleSdpObserver("rollbackLocalOffer") {
                    override fun onSetSuccess() {
                        rtcExecutor.execute {
                            val activePc = peerConnection ?: return@execute
                            isNegotiating = false
                            applyRemoteOfferAndAnswerLocked(activePc, roomSnapshot, sdpText)
                        }
                    }

                    override fun onSetFailure(error: String?) {
                        super.onSetFailure(error)
                        rtcExecutor.execute { isNegotiating = false }
                    }
                },
                SessionDescription(SessionDescription.Type.ROLLBACK, ""),
            )
            return
        }

        applyRemoteOfferAndAnswerLocked(pc, roomSnapshot, sdpText)
    }

    private fun applyRemoteOfferAndAnswerLocked(
        pc: PeerConnection,
        roomSnapshot: OnlineRoom,
        sdpText: String,
    ) {
        val offer = SessionDescription(SessionDescription.Type.OFFER, sdpText)
        pc.setRemoteDescription(
            object : SimpleSdpObserver("setRemoteOffer") {
                override fun onSetSuccess() {
                    rtcExecutor.execute {
                        val activePc = peerConnection ?: return@execute
                        hasRemoteDescription = true
                        flushPendingCandidatesLocked(activePc)
                        val answerConstraints = MediaConstraints().apply {
                            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "false"))
                        }
                        activePc.createAnswer(
                            object : SimpleSdpObserver("createAnswer") {
                                override fun onCreateSuccess(answerSdp: SessionDescription?) {
                                    val answer = answerSdp ?: return
                                    rtcExecutor.execute {
                                        val p = peerConnection ?: return@execute
                                        p.setLocalDescription(
                                            object : SimpleSdpObserver("setLocalAnswer") {
                                                override fun onSetSuccess() {
                                                    onSendSignal(roomSnapshot, TYPE_ANSWER, answer.description, "", 0)
                                                }
                                            },
                                            answer,
                                        )
                                    }
                                }
                            },
                            answerConstraints,
                        )
                    }
                }
            },
            offer,
        )
    }

    private fun handleRemoteAnswerLocked(pc: PeerConnection, sdpText: String) {
        if (pc.signalingState() != PeerConnection.SignalingState.HAVE_LOCAL_OFFER) return
        val answer = SessionDescription(SessionDescription.Type.ANSWER, sdpText)
        pc.setRemoteDescription(
            object : SimpleSdpObserver("setRemoteAnswer") {
                override fun onSetSuccess() {
                    rtcExecutor.execute {
                        val activePc = peerConnection ?: return@execute
                        hasRemoteDescription = true
                        flushPendingCandidatesLocked(activePc)
                    }
                }
            },
            answer,
        )
    }

    private fun handleRemoteCandidateLocked(pc: PeerConnection, signal: RtcSignal) {
        val candidate = IceCandidate(signal.sdpMid, signal.sdpMLineIndex, signal.sdp)
        if (!hasRemoteDescription) {
            pendingRemoteCandidates.add(candidate)
        } else {
            pc.addIceCandidate(candidate)
        }
    }

    private fun flushPendingCandidatesLocked(pc: PeerConnection) {
        if (pendingRemoteCandidates.isEmpty()) return
        for (candidate in pendingRemoteCandidates) {
            pc.addIceCandidate(candidate)
        }
        pendingRemoteCandidates.clear()
    }

    private fun activateRemoteAudioTrackLocked(track: AudioTrack, streamId: String) {
        remoteAudioTrack = track
        track.setEnabled(true)
        track.setVolume(1.0)
        audioDeviceModule?.setSpeakerMute(false)

        mainHandler.post {
            val unlocked = feedbackHelper.enterCommunicationMode(currentOutputDevice)
            _audioBlockedNeedsTap.value = !unlocked
            if (loggedRemoteTrackIds.add(track.id())) {
                Log.d(
                    TAG,
                    "ontrack streamId=$streamId kind=${track.kind()} enabled=${track.enabled()} muted=${!track.enabled()} state=${track.state()} playbackUnlocked=$unlocked",
                )
            }
        }
    }

    private fun ensureFactoryInitializedLocked() {
        if (factoryInitialized.compareAndSet(false, true)) {
            PeerConnectionFactory.initialize(
                PeerConnectionFactory.InitializationOptions.builder(appContext)
                    .setEnableInternalTracer(false)
                    .createInitializationOptions()
            )
        }
        if (peerConnectionFactory != null) return

        val useHwAec = JavaAudioDeviceModule.isBuiltInAcousticEchoCancelerSupported()
        val useHwNs = JavaAudioDeviceModule.isBuiltInNoiseSuppressorSupported()
        val adm = JavaAudioDeviceModule.builder(appContext)
            .setUseHardwareAcousticEchoCanceler(useHwAec)
            .setUseHardwareNoiseSuppressor(useHwNs)
            .setSamplesReadyCallback { audioSamples ->
                if (localMuted || !hasMicPermission) {
                    emitLocalSpeakingIfNeeded(false)
                    return@setSamplesReadyCallback
                }
                val bytes = audioSamples.data
                val sampleCount = bytes.size / 2
                if (sampleCount <= 0) return@setSamplesReadyCallback
                val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
                var peak = 0
                for (i in 0 until sampleCount) {
                    val sample = abs(buf.short.toInt())
                    if (sample > peak) peak = sample
                }
                emitLocalSpeakingIfNeeded(peak > SPEAKING_PEAK_THRESHOLD)
            }
            .setAudioRecordErrorCallback(
                object : JavaAudioDeviceModule.AudioRecordErrorCallback {
                    override fun onWebRtcAudioRecordInitError(errorMessage: String?) {
                        Log.w(TAG, "AudioRecord init error: $errorMessage")
                    }

                    override fun onWebRtcAudioRecordStartError(
                        errorCode: JavaAudioDeviceModule.AudioRecordStartErrorCode?,
                        errorMessage: String?,
                    ) {
                        Log.w(TAG, "AudioRecord start error ($errorCode): $errorMessage")
                    }

                    override fun onWebRtcAudioRecordError(errorMessage: String?) {
                        Log.w(TAG, "AudioRecord error: $errorMessage")
                    }
                }
            )
            .setAudioTrackErrorCallback(
                object : JavaAudioDeviceModule.AudioTrackErrorCallback {
                    override fun onWebRtcAudioTrackInitError(errorMessage: String?) {
                        Log.w(TAG, "AudioTrack init error: $errorMessage")
                    }

                    override fun onWebRtcAudioTrackStartError(
                        errorCode: JavaAudioDeviceModule.AudioTrackStartErrorCode?,
                        errorMessage: String?,
                    ) {
                        Log.w(TAG, "AudioTrack start error ($errorCode): $errorMessage")
                    }

                    override fun onWebRtcAudioTrackError(errorMessage: String?) {
                        Log.w(TAG, "AudioTrack error: $errorMessage")
                    }
                }
            )
            .createAudioDeviceModule()

        adm.setSpeakerMute(false)
        audioDeviceModule = adm

        peerConnectionFactory = PeerConnectionFactory.builder()
            .setAudioDeviceModule(adm)
            .createPeerConnectionFactory()
    }

    private fun emitLocalSpeakingIfNeeded(speaking: Boolean, force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (force || (speaking != lastSpeakingState && now - lastSpeakingEmitMs >= 200L)) {
            lastSpeakingState = speaking
            lastSpeakingEmitMs = now
            mainHandler.post { onLocalSpeakingChanged(speaking) }
        }
    }

    private fun disposeSessionLocked() {
        activeRoom = null
        activeRoomCode = null
        seenSignalIds.clear()
        loggedRemoteTrackIds.clear()
        pendingRemoteCandidates.clear()
        hasRemoteDescription = false
        isNegotiating = false
        initialOfferSent = false
        emitLocalSpeakingIfNeeded(false, force = true)

        try {
            localAudioTrack?.dispose()
        } catch (_: Exception) {
        }
        localAudioTrack = null
        localAudioSender = null

        try {
            localAudioSource?.dispose()
        } catch (_: Exception) {
        }
        localAudioSource = null
        remoteAudioTrack = null

        try {
            peerConnection?.close()
            peerConnection?.dispose()
        } catch (_: Exception) {
        }
        peerConnection = null

        try {
            peerConnectionFactory?.dispose()
        } catch (_: Exception) {
        }
        peerConnectionFactory = null

        try {
            audioDeviceModule?.release()
        } catch (_: Exception) {
        }
        audioDeviceModule = null
    }

    private open class SimpleSdpObserver(private val op: String) : SdpObserver {
        override fun onCreateSuccess(sdp: SessionDescription?) {}
        override fun onSetSuccess() {}
        override fun onCreateFailure(error: String?) {
            Log.w(TAG, "$op onCreateFailure: $error")
        }

        override fun onSetFailure(error: String?) {
            Log.w(TAG, "$op onSetFailure: $error")
        }
    }

    private companion object {
        const val TAG = "VoiceRtc"
        const val TYPE_OFFER = "offer"
        const val TYPE_ANSWER = "answer"
        const val TYPE_CANDIDATE = "candidate"
        const val SPEAKING_PEAK_THRESHOLD = 1200
        val factoryInitialized = AtomicBoolean(false)
    }
}
