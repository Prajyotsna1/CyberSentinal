/*
 * ScamCallMonitor: Live Cellular Call Speech-to-Text Pipeline
 */

package com.example.scamcallmonitor.stt

import com.example.scamcallmonitor.utils.AppLogger
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import java.io.Closeable
import java.io.File

/**
 * On-device offline Speech-to-Text engine powered by Vosk (Kaldi ASR).
 * Operates purely on 16kHz mono 16-bit linear PCM audio.
 *
 * Implements:
 * - Chunked acoustic decoding for optimal Viterbi lookahead
 * - Deduped partial transcription emissions to minimize UI jank
 * - Automatic pause/silence finalization so sentences commit promptly to transcript history
 */
class VoskSpeechToTextEngine(
    private val modelPath: String,
    private val onPartial: (String) -> Unit,
    private val onFinal: (String) -> Unit
) : Closeable {

    private var model: Model? = null
    private var recognizer: Recognizer? = null
    private var isInitialized = false

    private var lastPartialText: String = ""
    private var lastSpeechTimeMs: Long = 0L

    companion object {
        private const val SILENCE_TIMEOUT_MS = 1400L // Finalize utterance after 1.4s of pause
    }

    @Synchronized
    fun initialize(): Boolean {
        if (isInitialized) return true

        return try {
            val modelDir = File(modelPath)
            if (!modelDir.exists()) {
                AppLogger.e("VOSK_STT", "Model path does not exist: $modelPath")
                return false
            }

            AppLogger.i("VOSK_STT", "Loading Vosk acoustic model from $modelPath...")
            val loadedModel = Model(modelPath)
            val rec = Recognizer(loadedModel, 16000.0f)
            rec.setWords(true)

            model = loadedModel
            recognizer = rec
            isInitialized = true
            AppLogger.i("VOSK_STT", "Vosk STT engine initialized successfully at 16000 Hz.")
            true
        } catch (e: Exception) {
            AppLogger.e("VOSK_STT", "Failed to initialize Vosk engine: ${e.message}", e)
            false
        }
    }

    /**
     * Feeds a buffer of 16kHz mono 16-bit PCM samples into the recognizer.
     * Best results are achieved with chunks of ~200ms–300ms (3200–4800 samples).
     */
    @Synchronized
    fun feedAudio(pcm16kMono: ShortArray) {
        val rec = recognizer ?: return
        if (!isInitialized || pcm16kMono.isEmpty()) return

        try {
            if (rec.acceptWaveForm(pcm16kMono, pcm16kMono.size)) {
                val jsonStr = rec.result
                val text = parseTextFromJson(jsonStr)
                if (text.isNotBlank()) {
                    AppLogger.i("VOSK_STT", "Recognized sentence: \"$text\"")
                    onFinal(text)
                }
                lastPartialText = ""
                lastSpeechTimeMs = 0L
            } else {
                val jsonStr = rec.partialResult
                val partial = parsePartialFromJson(jsonStr)
                if (partial.isNotBlank()) {
                    lastSpeechTimeMs = System.currentTimeMillis()
                    if (partial != lastPartialText) {
                        lastPartialText = partial
                        onPartial(partial)
                    }
                }
            }
        } catch (e: Exception) {
            AppLogger.e("VOSK_STT", "Error processing audio in Vosk recognizer: ${e.message}", e)
        }
    }

    /**
     * Checks if the speaker has paused speaking for longer than SILENCE_TIMEOUT_MS.
     * If so, automatically commits the partial sentence to final history.
     */
    @Synchronized
    fun checkSilenceTimeout() {
        val rec = recognizer ?: return
        if (!isInitialized || lastPartialText.isBlank() || lastSpeechTimeMs == 0L) return

        val now = System.currentTimeMillis()
        if (now - lastSpeechTimeMs >= SILENCE_TIMEOUT_MS) {
            try {
                val jsonStr = rec.finalResult
                val text = parseTextFromJson(jsonStr)
                val finalText = if (text.isNotBlank()) text else lastPartialText
                if (finalText.isNotBlank()) {
                    AppLogger.i("VOSK_STT", "Silence timeout triggered, finalized sentence: \"$finalText\"")
                    onFinal(finalText)
                }
                lastPartialText = ""
                lastSpeechTimeMs = 0L
                rec.reset()
            } catch (e: Exception) {
                AppLogger.e("VOSK_STT", "Error in silence timeout finalization: ${e.message}", e)
            }
        }
    }

    /**
     * Finalizes the current utterance and flushes the remaining recognition buffer.
     */
    @Synchronized
    fun flush() {
        val rec = recognizer ?: return
        if (!isInitialized) return

        try {
            val jsonStr = rec.finalResult
            val text = parseTextFromJson(jsonStr)
            val finalText = if (text.isNotBlank()) text else lastPartialText
            if (finalText.isNotBlank()) {
                AppLogger.i("VOSK_STT", "Final flushed sentence: \"$finalText\"")
                onFinal(finalText)
            }
            lastPartialText = ""
            lastSpeechTimeMs = 0L
            rec.reset()
        } catch (e: Exception) {
            AppLogger.e("VOSK_STT", "Error flushing recognizer: ${e.message}", e)
        }
    }

    private fun parseTextFromJson(json: String): String {
        return try {
            JSONObject(json).optString("text", "").trim()
        } catch (_: Exception) {
            ""
        }
    }

    private fun parsePartialFromJson(json: String): String {
        return try {
            JSONObject(json).optString("partial", "").trim()
        } catch (_: Exception) {
            ""
        }
    }

    @Synchronized
    override fun close() {
        AppLogger.i("VOSK_STT", "Closing Vosk STT engine...")
        flush()
        runCatching { recognizer?.close() }
        runCatching { model?.close() }
        recognizer = null
        model = null
        isInitialized = false
    }
}
