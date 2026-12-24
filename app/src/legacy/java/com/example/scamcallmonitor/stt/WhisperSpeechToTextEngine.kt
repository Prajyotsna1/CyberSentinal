/*
 * ScamCallMonitor: Live Cellular Call Speech-to-Text Pipeline
 */

package com.example.scamcallmonitor.stt

import com.example.scamcallmonitor.utils.AppLogger
import com.whispercpp.whisper.WhisperContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File

/**
 * On-device offline Speech-to-Text engine powered by OpenAI Whisper Tiny (whisper.cpp).
 * Transcribes 16kHz mono audio float arrays [-1.0f, 1.0f] with high accuracy,
 * punctuation, and accent comprehension.
 */
class WhisperSpeechToTextEngine(
    private val modelPath: String
) : Closeable {

    private var context: WhisperContext? = null
    private var isInitialized = false

    suspend fun initialize(): Boolean = withContext(Dispatchers.IO) {
        if (isInitialized && context != null) return@withContext true

        try {
            val modelFile = File(modelPath)
            if (!modelFile.exists()) {
                AppLogger.e("WHISPER_STT", "Model file does not exist: $modelPath")
                return@withContext false
            }

            AppLogger.i("WHISPER_STT", "Loading Whisper Tiny model from $modelPath (${modelFile.length() / (1024 * 1024)} MB)...")
            val ctx = WhisperContext.createContextFromFile(modelPath)
            context = ctx
            isInitialized = true
            AppLogger.i("WHISPER_STT", "Whisper Tiny engine initialized successfully!")
            true
        } catch (e: Exception) {
            AppLogger.e("WHISPER_STT", "Failed to initialize Whisper engine")
            false
        }
    }

    /**
     * Transcribes 16kHz mono normalized float samples [-1.0f, 1.0f].
     */
    suspend fun transcribe(samples: FloatArray): String = withContext(Dispatchers.Default) {
        val ctx = context ?: return@withContext ""
        if (!isInitialized || samples.isEmpty()) return@withContext ""

        try {
            cleanWhisperOutput(ctx.transcribeData(samples, printTimestamp = false))
        } catch (e: Exception) {
            AppLogger.e("WHISPER_STT", "Error during Whisper transcription")
            ""
        }
    }

    private fun cleanWhisperOutput(text: String): String {
        return text
            .replace(Regex("\\[.*?\\]"), "") // Remove [BLANK_AUDIO], [MUSIC], etc.
            .replace(Regex("\\(.*?\\)"), "") // Remove (music), etc.
            .replace("\n", " ")
            .trim()
    }

    override fun close() {
        AppLogger.i("WHISPER_STT", "Closing Whisper STT engine...")
        val ctx = context
        context = null
        isInitialized = false
        if (ctx != null) {
            kotlinx.coroutines.runBlocking {
                runCatching { ctx.release() }
            }
        }
    }
}
