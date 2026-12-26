package com.example.scamcallmonitor.pilot

import android.content.Context
import android.media.AudioAttributes
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.CompletableDeferred
import org.webrtc.*
import org.webrtc.audio.JavaAudioDeviceModule
import java.nio.ByteBuffer

internal enum class Signal(val language: Spoken? = null) {
    ENGLISH(Spoken.EN), VERIFIED, STOP, ALIVE, END,
    HINDI(Spoken.HI), MARATHI(Spoken.MR), HINGLISH(Spoken.MIXED), DECLINE, MISMATCH, REPEAT,
    OPT_SHADOW, OPT_DISCONNECT, VERIFIED_AUDIO, RECHECK, READY
}

/** One audio transceiver and a reliable, ordered control channel on this peer connection.
 * Main-thread owner. Native callbacks only hand off audio or post fixed events. */
internal class VoicePeer(
    context: Context,
    private val connected: () -> Unit,
    private val event: (Signal) -> Unit,
    private val failed: () -> Unit
) : PeerConnection.Observer, DataChannel.Observer {
    // Only the instrumented emulator can replace outgoing audio with synthetic clips.
    // There is no intent, network message or preference that installs a source.
    companion object {
        @androidx.annotation.VisibleForTesting
        @Volatile internal var emulatorInput: JavaAudioDeviceModule.AudioBufferCallback? = null
            set(value) {
                check(android.os.Build.HARDWARE in setOf("ranchu", "goldfish"))
                field = value
            }
    }
    private val main = Handler(Looper.getMainLooper())
    private var closed = false
    private val gathered = CompletableDeferred<Unit>()
    private val opened = CompletableDeferred<Unit>()
    private var remoteTrack: AudioTrack? = null
    @Volatile var analysis: CallAudio? = null
    private val sink = AudioTrackSink { data, bits, rate, channels, frames, _ ->
        analysis?.samples(false, data, bits, rate, channels, frames)
    }

    init {
        PeerConnectionFactory.initialize(PeerConnectionFactory.InitializationOptions.builder(context.applicationContext)
            .createInitializationOptions())
    }

    private val module = JavaAudioDeviceModule.builder(context.applicationContext)
        .apply {
            emulatorInput?.let {
                // The bundled PCM and the analysis channel are both 16 kHz.
                setSampleRate(16000)
                setUseHardwareAcousticEchoCanceler(false)
                setUseHardwareNoiseSuppressor(false)
                setAudioBufferCallback(it)
            }
        }
        .setEnableVolumeLogger(false)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
        .setSamplesReadyCallback { sample ->
            val source = analysis ?: return@setSamplesReadyCallback
            source.samples(true, ByteBuffer.wrap(sample.data), 16, sample.sampleRate, sample.channelCount,
                sample.data.size / (2 * sample.channelCount))
        }.createAudioDeviceModule()
    // A single LAN exchange needs the current host interfaces before gathering completes.
    // Network changes invalidate this test session. There is no background ICE restart.
    private val factory = PeerConnectionFactory.builder().setAudioDeviceModule(module)
        .setOptions(PeerConnectionFactory.Options().apply { disableNetworkMonitor = true })
        .createPeerConnectionFactory()
    private val source = factory.createAudioSource(MediaConstraints().apply {
        if (emulatorInput != null) {
            for (name in listOf("googEchoCancellation", "googNoiseSuppression", "googHighpassFilter", "googAutoGainControl"))
                optional.add(MediaConstraints.KeyValuePair(name, "false"))
        }
    })
    private val mic = factory.createAudioTrack("voice", source)
    private val peer = checkNotNull(factory.createPeerConnection(
        PeerConnection.RTCConfiguration(emptyList()).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            rtcpMuxPolicy = PeerConnection.RtcpMuxPolicy.REQUIRE
        }, this))
    private val channel = peer.createDataChannel("pilot-v2", DataChannel.Init().apply {
        negotiated = true
        id = 6
        ordered = true
    })

    init {
        Logging.enableLogToDebugOutput(Logging.Severity.LS_NONE)
        mic.setEnabled(false)
        peer.setAudioRecording(false)
        peer.setAudioPlayout(false)
        peer.addTrack(mic, listOf("audio"))
        channel.registerObserver(this)
    }

    fun active(on: Boolean, muted: Boolean) {
        if (closed) return
        mic.setEnabled(on && !muted)
        peer.setAudioRecording(on && !muted)
        peer.setAudioPlayout(on)
    }

    private class Description : SdpObserver {
        val created = CompletableDeferred<SessionDescription>()
        val applied = CompletableDeferred<Unit>()
        override fun onCreateSuccess(value: SessionDescription) { created.complete(value) }
        override fun onSetSuccess() { applied.complete(Unit) }
        override fun onSetFailure(message: String) { applied.completeExceptionally(IllegalStateException()) }
        override fun onCreateFailure(message: String) { created.completeExceptionally(IllegalStateException()) }
    }

    suspend fun describe(offer: Boolean): String {
        val observer = Description()
        if (offer) peer.createOffer(observer, MediaConstraints()) else peer.createAnswer(observer, MediaConstraints())
        val description = observer.created.await()
        peer.setLocalDescription(observer, description)
        observer.applied.await()
        gathered.await()
        return peer.localDescription.description.also { sdp ->
            require(sdp.lineSequence().any { it.startsWith("a=candidate:") && " typ host" in it })
        }
    }

    suspend fun remote(sdp: String, offer: Boolean) {
        val media = sdp.lineSequence().filter { it.startsWith("m=") }.toList()
        require(media.size == 2 && media.count { it.startsWith("m=audio ") && it.contains("UDP/TLS/RTP/SAVPF") } == 1 &&
            media.count { it.startsWith("m=application ") && it.contains("DTLS/SCTP") } == 1)
        val observer = Description()
        val type = if (offer) SessionDescription.Type.OFFER else SessionDescription.Type.ANSWER
        peer.setRemoteDescription(observer, SessionDescription(type, sdp))
        observer.applied.await()
    }

    suspend fun waitForPeer() { opened.await() }

    fun send(signal: Signal): Boolean = !closed && channel.state() == DataChannel.State.OPEN &&
        channel.bufferedAmount() < 128 && channel.send(DataChannel.Buffer(ByteBuffer.wrap(byteArrayOf(signal.ordinal.toByte())), true))

    fun close() {
        if (closed) return
        closed = true
        analysis = null
        remoteTrack?.removeSink(sink)
        channel.unregisterObserver()
        channel.close()
        channel.dispose()
        peer.dispose()
        mic.dispose()
        source.dispose()
        factory.dispose()
        module.release()
    }

    private fun post(block: () -> Unit) { main.post { if (!closed) block() } }
    private fun ready() {
        if (channel.state() == DataChannel.State.OPEN && remoteTrack != null && opened.complete(Unit)) connected()
    }

    override fun onMessage(buffer: DataChannel.Buffer) {
        if (!buffer.binary || buffer.data.remaining() != 1) return post(failed)
        val value = Signal.entries.getOrNull(buffer.data.get().toInt()) ?: return post(failed)
        post { event(value) }
    }

    override fun onStateChange() = post {
        when (channel.state()) {
            DataChannel.State.OPEN -> ready()
            DataChannel.State.CLOSED, DataChannel.State.CLOSING -> failed()
            else -> Unit
        }
    }
    override fun onAddTrack(receiver: RtpReceiver, streams: Array<MediaStream>) {
        val audio = receiver.track() as? AudioTrack ?: return post(failed)
        post {
            if (remoteTrack != null) return@post failed()
            remoteTrack = audio
            audio.addSink(sink)
            ready()
        }
    }
    override fun onConnectionChange(state: PeerConnection.PeerConnectionState) {
        if (state in listOf(PeerConnection.PeerConnectionState.DISCONNECTED, PeerConnection.PeerConnectionState.FAILED,
                PeerConnection.PeerConnectionState.CLOSED)) post(failed)
    }
    override fun onIceGatheringChange(state: PeerConnection.IceGatheringState) {
        if (state == PeerConnection.IceGatheringState.COMPLETE) gathered.complete(Unit)
    }
    override fun onRemoveTrack(receiver: RtpReceiver) = post(failed)
    override fun onDataChannel(unexpected: DataChannel) = post(failed)
    override fun onBufferedAmountChange(previousAmount: Long) = Unit
    override fun onIceConnectionChange(state: PeerConnection.IceConnectionState) = Unit
    override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
    override fun onIceCandidate(candidate: IceCandidate) = Unit
    override fun onIceCandidatesRemoved(candidates: Array<IceCandidate>) = Unit
    override fun onSignalingChange(state: PeerConnection.SignalingState) = Unit
    override fun onAddStream(stream: MediaStream) = Unit
    override fun onRemoveStream(stream: MediaStream) = Unit
    override fun onRenegotiationNeeded() = Unit
}
