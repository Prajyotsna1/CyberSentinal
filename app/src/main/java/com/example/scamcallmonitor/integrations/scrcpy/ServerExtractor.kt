/*
 * ScamCallMonitor: Live Cellular Call Audio Capture Prototype
 * Adapted from ShizuCallRecorder (GPL-3.0)
 */

package com.example.scamcallmonitor.integrations.scrcpy

import android.annotation.SuppressLint
import android.content.Context
import androidx.annotation.WorkerThread
import com.example.scamcallmonitor.BuildConfig
import com.example.scamcallmonitor.utils.AppLogger
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.security.MessageDigest

object ServerExtractor {

    @WorkerThread
    fun ensureServerFile(context: Context, serverPath: String): Boolean {
        val file = File(serverPath)
        if (file.exists() && verifyServerHash(file)) {
            AppLogger.d("SCRCPY_SERVER", "Server file already present and verified at $serverPath")
            return true
        }
        AppLogger.i("SCRCPY_SERVER", "Server file absent or hash mismatch; extracting from assets to $serverPath...")
        return extractFromAssets(context, file)
    }

    private fun extractFromAssets(context: Context, destFile: File): Boolean {
        return try {
            context.assets.open(BuildConfig.SCRCPY_SERVER_ASSET_NAME).use { inputStream ->
                writeFile(destFile, inputStream)
            }
            val verified = verifyServerHash(destFile)
            if (verified) {
                AppLogger.i("SCRCPY_SERVER", "Server extracted and verified: ${destFile.path}")
            } else {
                AppLogger.e("SCRCPY_SERVER", "Server extraction succeeded but hash verification FAILED!")
            }
            verified
        } catch (e: Exception) {
            AppLogger.e("SCRCPY_SERVER", "Asset extraction failed: ${e.message}", e)
            false
        }
    }

    @SuppressLint("SetWorldReadable")
    private fun writeFile(destFile: File, input: InputStream) {
        destFile.parentFile?.mkdirs()
        FileOutputStream(destFile).use { output ->
            val buffer = ByteArray(8 * 1024)
            var bytesRead = input.read(buffer)
            while (bytesRead > 0) {
                output.write(buffer, 0, bytesRead)
                bytesRead = input.read(buffer)
            }
        }
        // Make readable by shell (UID 2000)
        destFile.setReadable(true, false)
    }

    fun verifyServerHash(file: File): Boolean {
        if (!file.exists()) {
            AppLogger.e("SCRCPY_SERVER", "Cannot verify: file not found at ${file.path}")
            return false
        }

        return try {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { inputStream ->
                val buffer = ByteArray(8192)
                var bytesRead: Int
                while (inputStream.read(buffer).also { bytesRead = it } != -1) {
                    digest.update(buffer, 0, bytesRead)
                }
            }

            val actualHash = digest.digest().joinToString("") { byte -> "%02x".format(byte) }
            val matches = actualHash.equals(ScrcpyConfig.EXPECTED_SERVER_SHA256, ignoreCase = true)
            if (!matches) {
                AppLogger.w("SCRCPY_SERVER", "SHA-256 mismatch! expected=${ScrcpyConfig.EXPECTED_SERVER_SHA256} actual=$actualHash")
            }
            matches
        } catch (e: Exception) {
            AppLogger.e("SCRCPY_SERVER", "Hash verification error: ${e.message}", e)
            false
        }
    }
}
