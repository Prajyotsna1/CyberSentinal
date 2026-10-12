/*
 * ScamCallMonitor: Live Cellular Call Audio Capture & STT Pipeline
 *
 * PIPELINE ARCHITECTURE:
 * 1. Decodes streaming Opus audio packets to linear PCM via MediaCodec (Dispatchers.IO).
 * 2. Downsamples 48kHz audio to 16kHz mono with linear stereo mix and Bartlett anti-aliasing decimation.
 * 3. Enqueues 16kHz PCM chunks into an asynchronous Channel.
 * 4. A dedicated STT worker coroutine (Dispatchers.Default) applies Voice Activity Detection (VAD):
 *    - Keeps 200ms rolling pre-roll during silence to prevent consonant cutoff.
 *    - On speech detection (RMS > threshold), buffers the spoken utterance.
 *    - When speaker pauses (>600ms) or buffer reaches ~3.5s, feeds natural utterance to:
 *      * Primary (if API Key provided): Google Gemini 1.5 Flash Multimodal Audio API (real-time transcription + live scam evaluation).
 *      * Fallback: OpenAI Whisper Tiny (whisper.cpp) on-device offline model.
 *      * Secondary Fallback: Vosk offline engine.
 * 5. Emits real-time transcribed sentences and scam indicators to MonitorStateManager.
 */

package com.example.scamcallmonitor.consumer

import android.content.Context
import com.example.scamcallmonitor.ai.GeminiApiKeyManager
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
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

    // Asynchronous STT worker pipeline
    private val audioQueue = Channel<ShortArray>(capacity = 512)
    private val sttScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var sttWorkerJob: Job? = null

    companion object {
        private const val PRE_ROLL_SAMPLES = 3200      // ~200ms pre-roll to preserve first syllable
        private const val MIN_SPEECH_SAMPLES = 12800   // ~0.8s minimum speech to transcribe
        private const val MAX_SPEECH_SAMPLES = 56000   // ~3.5s maximum utterance before segmenting
        private const val PAUSE_DURATION_MS = 600L     // 600ms silence marks end of sentence
        private const val SILENCE_RMS_THRESHOLD = 220  // Below this is considered ambient pause/silence
        private const val VOSK_CHUNK_SAMPLES = 3200    // ~200ms for Vosk
    }

    init {
        initSttEngine()
        initAudioDecoder()
        startSttWorker()
    }

    private fun initSttEngine() {
        sttScope.launch {
            if (GeminiApiKeyManager.hasValidKey(context)) {
                activeEngineName = "Gemini 1.5 Flash"
                MonitorStateManager.updateGeminiStatus(true)
                MonitorStateManager.updateSttModelStatus(
                    isReady = true,
                    status = "Gemini 1.5 Flash Active"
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
                    if (!GeminiApiKeyManager.hasValidKey(context)) {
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
                    if (!GeminiApiKeyManager.hasValidKey(context)) {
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

            if (!GeminiApiKeyManager.hasValidKey(context)) {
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
                if (mono16kShorts.isNotEmpty()) {
                    audioQueue.trySend(mono16kShorts)
                }
            }
        )
    }

    private fun startSttWorker() {
        sttWorkerJob = sttScope.launch {
            val sampleBuffer = ArrayList<Short>(MAX_SPEECH_SAMPLES + PRE_ROLL_SAMPLES)
            var lastSpeechTimeMs = 0L
            var hasSpeechInBuffer = false
            var lastLogTimeMs = 0L

            while (isActive) {
                val chunk = audioQueue.tryReceive().getOrNull()

                if (chunk != null) {
                    var chunkRmsSum = 0L
                    for (sample in chunk) {
                        sampleBuffer.add(sample)
                        chunkRmsSum += abs(sample.toInt())
                    }
                    val chunkAvgAmp = (chunkRmsSum / chunk.size).toInt()
                    val now = System.currentTimeMillis()

                    if (chunkAvgAmp > SILENCE_RMS_THRESHOLD) {
                        hasSpeechInBuffer = true
                        lastSpeechTimeMs = now
                    }

                    // Periodic diagnostic log
                    if (now - lastLogTimeMs > 3000L) {
                        lastLogTimeMs = now
                        AppLogger.d(
                            "LIVE_AUDIO",
                            "VAD state: speech=$hasSpeechInBuffer | amp=$chunkAvgAmp | buf=${sampleBuffer.size} samples | engine=$activeEngineName"
                        )
                    }

                    if (!hasSpeechInBuffer) {
                        // Maintain rolling pre-roll during ambient silence
                        if (sampleBuffer.size > PRE_ROLL_SAMPLES) {
                            val discardCount = sampleBuffer.size - PRE_ROLL_SAMPLES
                            sampleBuffer.subList(0, discardCount).clear()
                        }
                    } else {
                        val silenceDuration = now - lastSpeechTimeMs
                        val isUtteranceComplete = (silenceDuration >= PAUSE_DURATION_MS && sampleBuffer.size >= MIN_SPEECH_SAMPLES)
                        val isBufferMax = sampleBuffer.size >= MAX_SPEECH_SAMPLES

                        if (isUtteranceComplete || isBufferMax) {
                            val count = sampleBuffer.size
                            val speechChunk = ShortArray(count) { i -> sampleBuffer[i] }
                            sampleBuffer.clear()
                            hasSpeechInBuffer = false

                            transcribeUtterance(speechChunk)
                        }
                    }
                } else {
                    // Check silence timeout when queue is idle
                    val now = System.currentTimeMillis()

                    if (hasSpeechInBuffer) {
                        val silenceDuration = now - lastSpeechTimeMs
                        if (silenceDuration >= PAUSE_DURATION_MS && sampleBuffer.size >= MIN_SPEECH_SAMPLES) {
                            val count = sampleBuffer.size
                            val speechChunk = ShortArray(count) { i -> sampleBuffer[i] }
                            sampleBuffer.clear()
                            hasSpeechInBuffer = false

                            transcribeUtterance(speechChunk)
                        } else if (silenceDuration > 2000L && sampleBuffer.size < MIN_SPEECH_SAMPLES) {
                            // Transient noise click - discard
                            sampleBuffer.clear()
                            hasSpeechInBuffer = false
                        }
                    }

                    delay(20L)
                }
            }
        }
    }

    private suspend fun transcribeUtterance(pcmSamples: ShortArray) {
        if (pcmSamples.isEmpty()) return

        // Priority 1: Gemini 1.5 Flash Multimodal Audio API
        if (GeminiApiKeyManager.hasValidKey(context)) {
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
            AppLogger.w("LIVE_AUDIO", "Gemini audio transcription returned null; falling back to local Whisper Tiny.")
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
        sttWorkerJob?.cancel()
        sttScope.cancel()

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
