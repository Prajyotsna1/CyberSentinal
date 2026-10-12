/*
 * ScamCallMonitor: Live Cellular Call Speech-to-Text Pipeline
 */

package com.example.scamcallmonitor.stt

import android.content.Context
import com.example.scamcallmonitor.utils.AppLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URI

/**
 * Manages downloading and storage of the offline Whisper Tiny model (ggml-tiny.en.bin).
 */
object WhisperModelManager {

    private const val MODEL_FILENAME = "ggml-tiny.en.bin"
    private const val MODEL_URL = "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-tiny.en.bin"
    private const val MIN_VALID_SIZE_BYTES = 70_000_000L // ~74.1 MB

    fun getModelFile(context: Context): File {
        val modelsDir = File(context.filesDir, "models")
        if (!modelsDir.exists()) {
            modelsDir.mkdirs()
        }
        return File(modelsDir, MODEL_FILENAME)
    }

    fun isModelReady(context: Context): Boolean {
        val file = getModelFile(context)
        return file.exists() && file.length() >= MIN_VALID_SIZE_BYTES
    }

    suspend fun downloadModel(
        context: Context,
        onProgress: (Int) -> Unit = {}
    ): Result<File> = withContext(Dispatchers.IO) {
        val destFile = getModelFile(context)
        val tempFile = File(destFile.parentFile, "$MODEL_FILENAME.download")

        try {
            if (isModelReady(context)) {
                AppLogger.i("WHISPER_MODEL", "Whisper model already exists and is valid at ${destFile.absolutePath}")
                onProgress(100)
                return@withContext Result.success(destFile)
            }

            AppLogger.i("WHISPER_MODEL", "Starting download of Whisper Tiny model from $MODEL_URL...")
            val url = URI(MODEL_URL).toURL()
            var connection = url.openConnection() as HttpURLConnection
            connection.instanceFollowRedirects = true
            connection.connectTimeout = 30000
            connection.readTimeout = 120000

            var status = connection.responseCode
            // Follow redirects manually if needed
            var redirectCount = 0
            while ((status == HttpURLConnection.HTTP_MOVED_TEMP || status == HttpURLConnection.HTTP_MOVED_PERM || status == HttpURLConnection.HTTP_SEE_OTHER) && redirectCount < 5) {
                val newUrl = connection.getHeaderField("Location")
                AppLogger.d("WHISPER_MODEL", "Following redirect to $newUrl")
                connection.disconnect()
                connection = URI(newUrl).toURL().openConnection() as HttpURLConnection
                connection.connectTimeout = 30000
                connection.readTimeout = 120000
                status = connection.responseCode
                redirectCount++
            }

            if (status != HttpURLConnection.HTTP_OK) {
                throw IllegalStateException("HTTP error $status: ${connection.responseMessage}")
            }

            val totalBytes = connection.contentLengthLong
            AppLogger.i("WHISPER_MODEL", "Downloading $totalBytes bytes...")

            connection.inputStream.use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var bytesRead: Int
                    var totalRead = 0L
                    var lastPercent = -1

                    while (input.read(buffer).also { bytesRead = it } != -1) {
                        output.write(buffer, 0, bytesRead)
                        totalRead += bytesRead

                        if (totalBytes > 0) {
                            val percent = ((totalRead * 100) / totalBytes).toInt().coerceIn(0, 100)
                            if (percent != lastPercent) {
                                lastPercent = percent
                                onProgress(percent)
                            }
                        }
                    }
                }
            }

            if (tempFile.length() < MIN_VALID_SIZE_BYTES) {
                tempFile.delete()
                throw IllegalStateException("Downloaded file is incomplete (${tempFile.length()} bytes)")
            }

            if (destFile.exists()) destFile.delete()
            if (!tempFile.renameTo(destFile)) {
                tempFile.copyTo(destFile, overwrite = true)
                tempFile.delete()
            }

            AppLogger.i("WHISPER_MODEL", "Whisper Tiny model ready: ${destFile.absolutePath} (${destFile.length()} bytes)")
            onProgress(100)
            Result.success(destFile)
        } catch (e: Exception) {
            AppLogger.e("WHISPER_MODEL", "Failed to download Whisper model: ${e.message}", e)
            tempFile.delete()
            Result.failure(e)
        }
    }
}
