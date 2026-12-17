/*
 * ScamCallMonitor: Live Cellular Call Audio Capture & STT Pipeline
 *
 * PIPELINE ARCHITECTURE:
 * 1. Decodes streaming Opus audio packets to linear PCM via MediaCodec (Dispatchers.IO).
 * 2. Downsamples 48kHz audio to 16kHz mono with linear stereo mix and Bartlett anti-aliasing decimation.
 * 3. Enqueues 16kHz PCM chunks into an asynchronous Channel.
 * 4. A VAD worker coroutine applies adaptive Voice Activity Detection and never blocks on inference:
 *    - Keeps 200ms rolling pre-roll during silence to prevent consonant cutoff.
 *    - Learns the line's noise floor; speech = mean |amplitude| > 2.5x floor.
 *    - When the speaker pauses (600ms of silent audio) or buffer reaches ~7s, queues the utterance.
 * 4b. A separate transcription worker feeds queued utterances to:
 *      * Primary (if API Key provided): Google Gemini 1.5 Flash Multimodal Audio API (real-time transcription + live scam evaluation).
 *      * Fallback: OpenAI Whisper Tiny (whisper.cpp) on-device offline model.
 *      * Secondary Fallback: Vosk offline engine.
 * 5. Emits real-time transcribed sentences and scam indicators to MonitorStateManager.
 */

package com.example.scamcallmonitor.consumer

import android.content.Context
import com.example.scamcallmonitor.ai.GeminiApiKeyManager
import com.example.scamcallmonitor.alerts.SpokenAlertManager
import com.example.scamcallmonitor.ai.GeminiSpeechEngine
import com.example.scamcallmonitor.integrations.scrcpy.ScrcpyAudioCodec
import com.example.scamcallmonitor.integrations.scrcpy.ScrcpyClient
import com.example.scamcallmonitor.state.MonitorStateManager
import com.example.scamcallmonitor.state.PacketInfo
import com.example.scamcallmonitor.stt.OpusAudioDecoder
import com.example.scamcallmonitor.stt.PcmAudioResampler
import com.example.scamcallmonitor.stt.VoskModelManager
import com.example.scamcallmonitor.stt.VoskSpeechToTextEngine
import com.example.scamcallmonitor.stt.WhisperModelManager
import com.example.scamcallmonitor.stt.WhisperSpeechToTextEngine
import com.example.scamcallmonitor.utils.AppLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs

class LiveAudioConsumer(
    private val context: Context,
    private val expectedCodec: ScrcpyAudioCodec
) : ScrcpyClient.AudioPacketListener {

    private val sequenceCounter = AtomicLong(0)
    private var lastPacketTimeNs: Long = 0
    private var resolvedCodecName: String = expectedCodec.cliKey.uppercase()

    // Audio Resampler & Decoder
    private val resampler = PcmAudioResampler()
    private var decoder: OpusAudioDecoder? = null

    // STT & AI Engines
    private val geminiEngine = GeminiSpeechEngine(context)
    private var whisperEngine: WhisperSpeechToTextEngine? = null
    private var voskEngine: VoskSpeechToTextEngine? = null
    private var activeEngineName: String = "None"

    // Asynchronous STT pipeline: decoder -> audioQueue -> VAD worker -> utteranceQueue -> transcription worker.
    // The VAD worker never waits on network/inference, so audio is never dropped while Gemini/Whisper run.
    private val audioQueue = Channel<ShortArray>(capacity = 1024)
    private val utteranceQueue = Channel<ShortArray>(capacity = MAX_PENDING_UTTERANCES)
    private val pendingUtterances = AtomicInteger(0)
    private val droppedAudioChunks = AtomicLong(0)
    private val sttScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var vadWorkerJob: Job? = null
    private var transcriptionWorkerJob: Job? = null

    /** When Gemini fails, skip it until this time so we fall back to on-device STT immediately. */
    @Volatile private var geminiBackoffUntilMs = 0L

    companion object {
        private const val SAMPLES_PER_MS = 16                   // 16 kHz mono
        private const val PRE_ROLL_SAMPLES = 3200               // ~200ms pre-roll to preserve first syllable
        private const val MIN_SPEECH_SAMPLES = 9600             // ~0.6s minimum speech to transcribe
        // Up to ~7s per piece (still cut at natural 600ms pauses). 3.5s chopped sentences mid-word on
        // real calls ("is due on the 5th" -> "is you on-pint"); Whisper needs whole phrases for context.
        private const val MAX_SPEECH_SAMPLES = 112000           // ~7s maximum utterance before segmenting
        private const val PAUSE_SAMPLES = 600 * SAMPLES_PER_MS  // 600ms of silent *audio* ends a sentence
        private const val IDLE_FLUSH_MS = 600L                  // no packets for this long also ends a sentence
        private const val IDLE_DISCARD_MS = 2000L
        private const val MIN_VAD_THRESHOLD = 90.0              // adaptive threshold bounds (mean |amplitude|)
        private const val MAX_VAD_THRESHOLD = 600.0
        private const val VAD_NOISE_MULTIPLIER = 2.5
        private const val MAX_PENDING_UTTERANCES = 4
        private const val GEMINI_BACKOFF_MS = 30_000L
    }

    init {
        initSttEngine()
        initAudioDecoder()
        startVadWorker()
        startTranscriptionWorker()
    }

    private fun initSttEngine() {
        sttScope.launch {
            if (GeminiApiKeyManager.isCloudActive(context)) {
                activeEngineName = "Gemini (optional cloud mode)"
                MonitorStateManager.updateGeminiStatus(true)
                MonitorStateManager.updateSttModelStatus(
                    isReady = true,
                    status = "Gemini (optional cloud mode) active"
                )
                AppLogger.i("LIVE_AUDIO", "STT initialized with Gemini 1.5 Flash Audio API.")
            } else {
                MonitorStateManager.updateGeminiStatus(false)
            }

            // Always prepare local Whisper Tiny engine as offline fallback
            if (WhisperModelManager.isModelReady(context)) {
                val modelFile = WhisperModelManager.getModelFile(context)
                val engine = WhisperSpeechToTextEngine(modelFile.absolutePath)
                if (engine.initialize()) {
                    whisperEngine = engine
                    if (!GeminiApiKeyManager.isCloudActive(context)) {
                        activeEngineName = "Whisper Tiny"
                        MonitorStateManager.updateSttModelStatus(
                            isReady = true,
                            status = "Whisper Tiny Active (Offline)"
                        )
                    }
                    AppLogger.i("LIVE_AUDIO", "Whisper Tiny engine ready as offline fallback.")
                    return@launch
                }
            }

            // Fallback to Vosk if neither is available
            if (VoskModelManager.isModelReady(context)) {
                val modelDir = VoskModelManager.getModelDirectory(context)
                val engine = VoskSpeechToTextEngine(
                    modelPath = modelDir.absolutePath,
                    onPartial = { partial -> MonitorStateManager.updatePartialTranscript(partial) },
                    onFinal = { text -> MonitorStateManager.addFinalTranscript(text) }
                )
                if (engine.initialize()) {
                    voskEngine = engine
                    if (!GeminiApiKeyManager.isCloudActive(context)) {
                        activeEngineName = "Vosk"
                        MonitorStateManager.updateSttModelStatus(
                            isReady = true,
                            status = "Vosk STT Active (Offline)"
                        )
                    }
                    AppLogger.i("LIVE_AUDIO", "STT initialized with Vosk fallback engine.")
                    return@launch
                }
            }

            if (!GeminiApiKeyManager.isCloudActive(context)) {
                AppLogger.w("LIVE_AUDIO", "No offline speech model or Gemini API key ready.")
                MonitorStateManager.updateSttModelStatus(
                    isReady = false,
                    status = "Model or API Key Required"
                )
            }
        }
    }

    private fun initAudioDecoder() {
        decoder = OpusAudioDecoder(
            sampleRate = 48000,
            channelCount = 2,
            onPcmDecoded = { pcm48kBytes, channels ->
                val mono16kShorts = resampler.resample48kTo16kMono(pcm48kBytes, channels)
                if (mono16kShorts.isNotEmpty() && !audioQueue.trySend(mono16kShorts).isSuccess) {
                    val dropped = droppedAudioChunks.incrementAndGet()
                    if (dropped % 50L == 1L) {
                        AppLogger.w("LIVE_AUDIO", "Audio queue full - dropped $dropped PCM chunks so far")
                    }
                }
            }
        )
    }

    /** Fixed-capacity PCM buffer (no per-sample boxing like ArrayList<Short>). */
    private class PcmBuffer(capacity: Int) {
        private val data = ShortArray(capacity)
        var size = 0
            private set

        /** Appends as much of [chunk] (from [offset]) as fits; returns the number of samples copied. */
        fun append(chunk: ShortArray, offset: Int = 0): Int {
            val n = minOf(chunk.size - offset, data.size - size)
            System.arraycopy(chunk, offset, data, size, n)
            size += n
            return n
        }

        fun keepLast(n: Int) {
            if (size <= n) return
            System.arraycopy(data, size - n, data, 0, n)
            size = n
        }

        fun drain(): ShortArray = data.copyOf(size).also { size = 0 }
        fun clear() { size = 0 }
    }

    private fun startVadWorker() {
        vadWorkerJob = sttScope.launch {
            val buffer = PcmBuffer(MAX_SPEECH_SAMPLES + PRE_ROLL_SAMPLES)
            var hasSpeech = false
            var trailingSilenceSamples = 0
            var lastChunkTimeMs = System.currentTimeMillis()
            var noiseFloor = 60.0
            var lastLogTimeMs = 0L

            fun emitUtterance() {
                val utterance = buffer.drain()
                hasSpeech = false
                trailingSilenceSamples = 0
                enqueueUtterance(utterance)
            }

            while (isActive) {
                // Wait for audio instead of busy-polling; wake up periodically to check idle timeouts.
                val result = withTimeoutOrNull(100L) { audioQueue.receiveCatching() }
                if (result != null && result.isClosed) break
                val chunk = result?.getOrNull()
                val now = System.currentTimeMillis()

                if (chunk == null) {
                    // Stream idle (e.g. DTX during silence): close out or discard the pending utterance.
                    val idleMs = now - lastChunkTimeMs
                    if (hasSpeech && idleMs >= IDLE_FLUSH_MS && buffer.size >= MIN_SPEECH_SAMPLES) {
                        emitUtterance()
                    } else if (hasSpeech && idleMs >= IDLE_DISCARD_MS) {
                        buffer.clear(); hasSpeech = false; trailingSilenceSamples = 0
                    }
                    continue
                }
                lastChunkTimeMs = now

                // Our spoken warning is playing: its audio is in the recording. Finish any caller
                // speech captured before it, then drop audio until it ends (plus a short echo tail).
                if (SpokenAlertManager.isSpeakingOrJustSpoke(now)) {
                    if (hasSpeech && buffer.size >= MIN_SPEECH_SAMPLES) emitUtterance()
                    else { buffer.clear(); hasSpeech = false; trailingSilenceSamples = 0 }
                    continue
                }

                var ampSum = 0L
                for (sample in chunk) ampSum += abs(sample.toInt())
                val amp = ampSum.toDouble() / chunk.size

                // Adaptive noise floor: falls quickly, rises slowly, so steady line noise is learned
                // while short speech bursts barely move it.
                noiseFloor = if (amp < noiseFloor) noiseFloor * 0.8 + amp * 0.2 else noiseFloor * 0.995 + amp * 0.005
                val threshold = (noiseFloor * VAD_NOISE_MULTIPLIER).coerceIn(MIN_VAD_THRESHOLD, MAX_VAD_THRESHOLD)
                val isSpeechChunk = amp > threshold

                if (isSpeechChunk) {
                    hasSpeech = true
                    trailingSilenceSamples = 0
                } else if (hasSpeech) {
                    trailingSilenceSamples += chunk.size
                }

                // Append, splitting an utterance at MAX length if needed.
                var offset = 0
                while (offset < chunk.size) {
                    offset += buffer.append(chunk, offset)
                    if (buffer.size >= MAX_SPEECH_SAMPLES) {
                        if (hasSpeech) emitUtterance() else buffer.keepLast(PRE_ROLL_SAMPLES)
                    }
                }

                if (!hasSpeech) {
                    buffer.keepLast(PRE_ROLL_SAMPLES)   // rolling pre-roll during silence
                } else if (trailingSilenceSamples >= PAUSE_SAMPLES) {
                    if (buffer.size >= MIN_SPEECH_SAMPLES) {
                        emitUtterance()
                    } else {
                        // Too short to be words (click/cough): discard.
                        buffer.keepLast(PRE_ROLL_SAMPLES); hasSpeech = false; trailingSilenceSamples = 0
                    }
                }

                if (now - lastLogTimeMs > 3000L) {
                    lastLogTimeMs = now
                    AppLogger.d(
                        "LIVE_AUDIO",
                        "VAD: speech=$hasSpeech amp=${amp.toInt()} floor=${noiseFloor.toInt()} thr=${threshold.toInt()} " +
                            "buf=${buffer.size} pending=${pendingUtterances.get()} engine=$activeEngineName"
                    )
                }
            }
        }
    }

    /** Queues an utterance for transcription; if the transcriber is far behind, the oldest is dropped. */
    private fun enqueueUtterance(utterance: ShortArray) {
        if (utteranceQueue.trySend(utterance).isSuccess) {
            pendingUtterances.incrementAndGet()
        } else {
            // Keep the newest speech: for live scam detection, what is said now matters most.
            if (utteranceQueue.tryReceive().isSuccess) pendingUtterances.decrementAndGet()
            if (utteranceQueue.trySend(utterance).isSuccess) pendingUtterances.incrementAndGet()
            AppLogger.w("LIVE_AUDIO", "Transcriber backlog full; dropped oldest utterance.")
        }
        MonitorStateManager.setTranscribing(true)
    }

    private fun startTranscriptionWorker() {
        transcriptionWorkerJob = sttScope.launch {
            for (utterance in utteranceQueue) {
                try {
                    transcribeUtterance(utterance)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    AppLogger.e("LIVE_AUDIO", "Transcription failed: ${e.message}", e)
                } finally {
                    if (pendingUtterances.decrementAndGet() <= 0) MonitorStateManager.setTranscribing(false)
                }
            }
        }
    }

    private suspend fun transcribeUtterance(pcmSamples: ShortArray) {
        if (pcmSamples.isEmpty()) return

        // Priority 1: Gemini multimodal audio API (skipped during back-off after a failure)
        if (GeminiApiKeyManager.isCloudActive(context) && System.currentTimeMillis() >= geminiBackoffUntilMs) {
            val geminiResult = geminiEngine.processAudioChunk(pcmSamples)
            if (geminiResult != null) {
                if (geminiResult.transcript.isNotBlank()) {
                    MonitorStateManager.addFinalTranscript(geminiResult.transcript)
                }
                MonitorStateManager.updateScamEvaluation(
                    isScam = geminiResult.isScam,
                    score = geminiResult.scamScore,
                    tactic = geminiResult.scamTactic,
                    reasons = geminiResult.scamReasons,
                    explanation = geminiResult.explanation,
                    urgency = geminiResult.urgency
                )
                return
            }
            geminiBackoffUntilMs = System.currentTimeMillis() + GEMINI_BACKOFF_MS
            AppLogger.w("LIVE_AUDIO", "Gemini failed; using on-device STT for the next ${GEMINI_BACKOFF_MS / 1000}s.")
        }

        // Priority 2: On-device Whisper Tiny
        val whisper = whisperEngine
        if (whisper != null) {
            val floatSamples = FloatArray(pcmSamples.size) { i ->
                (pcmSamples[i] / 32768.0f).coerceIn(-1.0f, 1.0f)
            }
            val text = whisper.transcribe(floatSamples)
            if (text.isNotBlank()) {
                MonitorStateManager.addFinalTranscript(text)
            }
            return
        }

        // Priority 3: On-device Vosk
        val vosk = voskEngine
        if (vosk != null) {
            vosk.feedAudio(pcmSamples)
        }
    }

    override fun onMetadataReceived(codec: ScrcpyAudioCodec) {
        resolvedCodecName = codec.cliKey.uppercase()
        AppLogger.i("SCRCPY_CLIENT", "Metadata received: Codec=$resolvedCodecName (FourCC=0x${codec.codecFourCC.toString(16)})")
        MonitorStateManager.updateStreamStatus(connected = true, codec = resolvedCodecName)
    }

    override fun onAudioPacket(packet: ScrcpyClient.AudioPacket) {
        val seq = sequenceCounter.incrementAndGet()
        val nowNs = System.nanoTime()
        val deltaMs = if (lastPacketTimeNs == 0L) 0L else (nowNs - lastPacketTimeNs) / 1_000_000
        lastPacketTimeNs = nowNs

        val packetInfo = PacketInfo(
            sequenceNumber = seq,
            sizeBytes = packet.data.size,
            pts = packet.pts,
            codec = resolvedCodecName,
            isConfig = packet.isConfigPacket,
            deltaMs = deltaMs,
            timestampMs = System.currentTimeMillis()
        )

        if (seq % 100L == 0L || packet.isConfigPacket) {
            AppLogger.d(
                "LIVE_AUDIO",
                "packet received | seq=$seq | size=${packetInfo.sizeBytes} bytes | pts=${packetInfo.pts} | " +
                "codec=${packetInfo.codec} | isConfig=${packetInfo.isConfig} | deltaMs=${packetInfo.deltaMs}ms"
            )
        }

        MonitorStateManager.onPacketReceived(packetInfo)

        if (packet.isConfigPacket) {
            decoder?.initializeWithCsd(packet.data)
        } else {
            decoder?.decodePacket(packet.data, packet.pts)
        }
    }

    override fun onStreamEnd(error: String?) {
        val total = sequenceCounter.get()
        if (error != null) {
            AppLogger.e("LIVE_AUDIO", "Stream ended with error: $error | totalPackets=$total")
        } else {
            AppLogger.i("LIVE_AUDIO", "Stream ended normally (EOF) | totalPackets=$total")
        }

        audioQueue.close()
        utteranceQueue.close()
        vadWorkerJob?.cancel()
        transcriptionWorkerJob?.cancel()
        sttScope.cancel()
        MonitorStateManager.setTranscribing(false)

        whisperEngine?.close()
        whisperEngine = null

        voskEngine?.flush()
        voskEngine?.close()
        voskEngine = null

        decoder?.close()
        decoder = null
        resampler.reset()

        MonitorStateManager.updateStreamStatus(connected = false)
    }
}
