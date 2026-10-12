/*
 * ScamCallMonitor: Live Cellular Call Speech-to-Text Pipeline
 */

package com.example.scamcallmonitor.stt

import android.content.Context
import com.example.scamcallmonitor.utils.AppLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.util.zip.ZipInputStream

/**
 * Manages downloading, extracting, and verifying the offline Vosk English speech model.
 */
object VoskModelManager {

    const val MODEL_DIR_NAME = "vosk-model-small-en-us-0.15"
    private const val MODEL_DOWNLOAD_URL = "https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip"

    fun getModelDirectory(context: Context): File {
        val modelsParent = File(context.filesDir, "models")
        if (!modelsParent.exists()) {
            modelsParent.mkdirs()
        }
        return File(modelsParent, MODEL_DIR_NAME)
    }

    /**
     * Checks if the offline model is fully extracted and ready.
     */
    fun isModelReady(context: Context): Boolean {
        val modelDir = getModelDirectory(context)
        if (!modelDir.exists() || !modelDir.isDirectory) return false
        val amDir = File(modelDir, "am")
        val confDir = File(modelDir, "conf")
        return amDir.exists() || confDir.exists()
    }

    /**
     * Downloads and extracts the Vosk small English model in background.
     */
    suspend fun downloadAndExtractModel(
        context: Context,
        onProgress: (percent: Int, status: String) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        val targetDir = getModelDirectory(context)
        if (isModelReady(context)) {
            AppLogger.i("VOSK_MODEL", "Model already present at ${targetDir.absolutePath}")
            return@withContext Result.success(targetDir.absolutePath)
        }

        val tempZipFile = File(context.cacheDir, "vosk_model_temp.zip")
        try {
            onProgress(0, "Connecting to download server...")
            AppLogger.i("VOSK_MODEL", "Downloading offline model from $MODEL_DOWNLOAD_URL...")

            val connection = URI(MODEL_DOWNLOAD_URL).toURL().openConnection() as HttpURLConnection
            connection.connectTimeout = 15000
            connection.readTimeout = 30000
            connection.instanceFollowRedirects = true
            connection.connect()

            val responseCode = connection.responseCode
            if (responseCode !in 200..299) {
                throw IllegalStateException("Server returned HTTP $responseCode")
            }

            val totalBytes = connection.contentLength.toLong()
            var downloadedBytes = 0L

            connection.inputStream.use { input ->
                FileOutputStream(tempZipFile).use { output ->
                    val buffer = ByteArray(8192)
                    var bytesRead: Int
                    var lastPercentReported = -1

                    while (input.read(buffer).also { bytesRead = it } != -1) {
                        output.write(buffer, 0, bytesRead)
                        downloadedBytes += bytesRead

                        if (totalBytes > 0) {
                            val percent = ((downloadedBytes * 100) / totalBytes).toInt()
                            if (percent != lastPercentReported) {
                                lastPercentReported = percent
                                val mbDownloaded = String.format("%.1f", downloadedBytes / (1024f * 1024f))
                                val mbTotal = String.format("%.1f", totalBytes / (1024f * 1024f))
                                onProgress(percent, "Downloading model: $mbDownloaded MB / $mbTotal MB ($percent%)")
                            }
                        }
                    }
                }
            }

            onProgress(100, "Extracting offline model files...")
            AppLogger.i("VOSK_MODEL", "Extracting model zip to ${targetDir.parentFile?.absolutePath}...")

            val modelsParent = targetDir.parentFile ?: context.filesDir
            extractZip(tempZipFile, modelsParent)

            tempZipFile.delete()

            if (!isModelReady(context)) {
                // If extracted with nested folder name or subfolder
                val candidates = modelsParent.listFiles { f -> f.isDirectory && f.name.contains("vosk-model") }
                if (candidates != null && candidates.isNotEmpty()) {
                    val candidate = candidates[0]
                    if (candidate.absolutePath != targetDir.absolutePath) {
                        candidate.renameTo(targetDir)
                    }
                }
            }

            if (isModelReady(context)) {
                AppLogger.i("VOSK_MODEL", "Vosk model successfully extracted at ${targetDir.absolutePath}")
                onProgress(100, "Model ready!")
                Result.success(targetDir.absolutePath)
            } else {
                Result.failure(IllegalStateException("Model verification failed after extraction."))
            }
        } catch (e: Exception) {
            AppLogger.e("VOSK_MODEL", "Failed to download/extract model: ${e.message}", e)
            tempZipFile.delete()
            Result.failure(e)
        }
    }

    private fun extractZip(zipFile: File, outputDir: File) {
        ZipInputStream(BufferedInputStream(zipFile.inputStream())).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val newFile = File(outputDir, entry.name)
                if (entry.isDirectory) {
                    newFile.mkdirs()
                } else {
                    newFile.parentFile?.mkdirs()
                    FileOutputStream(newFile).use { fos ->
                        zis.copyTo(fos)
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
    }
}
