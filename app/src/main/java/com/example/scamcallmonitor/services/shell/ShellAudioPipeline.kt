/*
 * ScamCallMonitor: Live Cellular Call Audio Capture Prototype
 * Adapted from ShizuCallRecorder (GPL-3.0)
 */

package com.example.scamcallmonitor.services.shell

import android.net.LocalServerSocket
import android.net.LocalSocket
import android.os.ParcelFileDescriptor
import com.example.scamcallmonitor.integrations.scrcpy.ScrcpyAudioCodec
import com.example.scamcallmonitor.integrations.scrcpy.ScrcpyAudioSource
import com.example.scamcallmonitor.integrations.scrcpy.ScrcpyConfig
import com.example.scamcallmonitor.integrations.scrcpy.ServerExtractor
import com.example.scamcallmonitor.utils.AppLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.IOException
import java.io.InterruptedIOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Manages the privileged audio capture pipeline inside the shell process (UID 2000).
 *
 * Flow:
 *   LocalServerSocket ◄── scrcpy-server (socket output)
 *          │
 *   AudioRelayCoroutine (copies socket stream into kernel pipe write-end)
 *          │
 *   Kernel Pipe read-end ──► Handed back to App process via Binder
 */
class ShellAudioPipeline {

    private companion object {
        const val RELAY_BUFFER_SIZE = 32 * 1024
        const val PROCESS_STOP_GRACE_PERIOD_SEC = 2L
    }

    private val isRecordingActive = AtomicBoolean(false)

    private var scrcpyProcess: Process? = null
    private var serverSocket: LocalServerSocket? = null
    private var clientConnection: LocalSocket? = null
    private var audioWriteEnd: ParcelFileDescriptor? = null
    private var shellScope: CoroutineScope? = null
    private var audioPipeRelayJob: Job? = null

    fun startCapture(
        audioSource: String,
        audioCodec: String,
        audioBitRate: Int,
        serverPath: String,
        isDebuggingModeEnabled: Boolean
    ): ParcelFileDescriptor? {
        if (isRecordingActive.get()) {
            AppLogger.w("AUDIO_PIPELINE", "Existing capture session detected; cleanly stopping previous session first...")
            stopCapture()
        }

        try {
            AppLogger.i("AUDIO_PIPELINE", "Initializing ShellAudioPipeline (source=$audioSource, codec=$audioCodec, bitrate=$audioBitRate)...")

            // 1. Verify scrcpy-server JAR
            val serverJarFile = File(serverPath)
            if (!serverJarFile.exists() || !ServerExtractor.verifyServerHash(serverJarFile)) {
                AppLogger.e("AUDIO_PIPELINE", "Server JAR absent or hash verification failed at $serverPath")
                return null
            }

            // 2. Create Kernel Pipe
            val pipe = ParcelFileDescriptor.createPipe()
            val pipeReadEnd = pipe[0]
            val pipeWriteEnd = pipe[1]
            audioWriteEnd = pipeWriteEnd

            // 3. Create Local Unix-domain Socket Server
            val socketName = ScrcpyConfig.getRandomSocketName()
            val serverFullSocketName = ScrcpyConfig.SERVER_SOCKET_NAME_PREFIX + socketName
            serverSocket = LocalServerSocket(serverFullSocketName)
            AppLogger.i("AUDIO_PIPELINE", "Listening on abstract socket '$serverFullSocketName'")

            shellScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

            // Start relay coroutine before spawning scrcpy-server so accept() is ready
            spawnAudioRelayCoroutine(isDebuggingModeEnabled)

            // 4. Build and spawn scrcpy-server process via app_process
            val audioSourceEnum = ScrcpyAudioSource.fromKey(audioSource)
            val audioCodecEnum = ScrcpyAudioCodec.fromKey(audioCodec)
            val serverArgs = ScrcpyConfig.buildServerArgs(socketName, audioSourceEnum, audioCodecEnum, audioBitRate)
            val launchCommand = mutableListOf("app_process", "/", ScrcpyConfig.SERVER_MAIN_CLASS).apply {
                addAll(serverArgs)
            }

            AppLogger.i("SCRCPY_SERVER", "Starting scrcpy-server: ${launchCommand.joinToString(" ")}")

            val scrcpyBuilder = ProcessBuilder(launchCommand).apply {
                environment()["CLASSPATH"] = serverPath
                redirectErrorStream(true)
            }

            scrcpyProcess = scrcpyBuilder.start()
            isRecordingActive.set(true)
            AppLogger.i("SCRCPY_SERVER", "scrcpy-server process spawned successfully!")

            spawnLogConsumerCoroutine(scrcpyProcess!!)
            spawnProcessMonitorCoroutine(scrcpyProcess!!)

            AppLogger.i("AUDIO_PIPELINE", "Capture pipeline active. Handing pipe read-end to app process.")
            return pipeReadEnd
        } catch (e: Exception) {
            AppLogger.e("AUDIO_PIPELINE", "Critical failure during pipeline startup: ${e.message}", e)
            stopCapture()
            return null
        }
    }

    fun stopCapture() {
        if (!isRecordingActive.compareAndSet(true, false)) {
            return
        }

        AppLogger.i("AUDIO_PIPELINE", "Stopping scrcpy-server process and tearing down pipeline...")
        runCatching { scrcpyProcess?.destroy() }

        try {
            scrcpyProcess?.waitFor(PROCESS_STOP_GRACE_PERIOD_SEC, TimeUnit.SECONDS)
        } catch (e: InterruptedException) {
            AppLogger.w("AUDIO_PIPELINE", "Interrupted waiting for scrcpy-server exit: ${e.message}")
        }

        runCatching {
            runBlocking {
                withTimeoutOrNull(2000L) {
                    audioPipeRelayJob?.join()
                }
            }
        }

        runCatching { shellScope?.cancel() }
        runCatching { clientConnection?.close() }
        runCatching { serverSocket?.close() }
        runCatching { audioWriteEnd?.close() }

        scrcpyProcess = null
        clientConnection = null
        serverSocket = null
        audioWriteEnd = null
        shellScope = null
        audioPipeRelayJob = null

        AppLogger.i("AUDIO_PIPELINE", "Capture pipeline cleanly stopped and all shell resources released.")
    }

    private fun spawnAudioRelayCoroutine(verbose: Boolean) {
        audioPipeRelayJob = shellScope?.launch(Dispatchers.IO) {
            try {
                AppLogger.d("AUDIO_PIPELINE", "AudioRelayCoroutine: Waiting for scrcpy-server connection...")
                val connection = serverSocket?.accept() ?: run {
                    AppLogger.w("AUDIO_PIPELINE", "Server socket was null or closed.")
                    return@launch
                }
                clientConnection = connection
                AppLogger.i("AUDIO_PIPELINE", "AudioRelayCoroutine: scrcpy-server connected to socket!")

                val sourceStream = connection.inputStream
                val destinationStream = ParcelFileDescriptor.AutoCloseOutputStream(audioWriteEnd)

                val buffer = ByteArray(RELAY_BUFFER_SIZE)
                var lastLogTimeMs = System.currentTimeMillis()

                while (isActive) {
                    val bytesRead = sourceStream.read(buffer)
                    if (bytesRead == -1) {
                        AppLogger.d("AUDIO_PIPELINE", "AudioRelayCoroutine: Socket EOF received.")
                        break
                    }
                    destinationStream.write(buffer, 0, bytesRead)

                    if (verbose && bytesRead > 0) {
                        val now = System.currentTimeMillis()
                        if (now - lastLogTimeMs >= 1000) {
                            lastLogTimeMs = now
                            AppLogger.v("AUDIO_PIPELINE", "Relayed $bytesRead bytes to kernel pipe.")
                        }
                    }
                }
            } catch (e: IOException) {
                if (isRecordingActive.get()) {
                    AppLogger.e("AUDIO_PIPELINE", "AudioRelayCoroutine I/O error: ${e.message}", e)
                }
            } finally {
                stopCapture()
            }
        }
    }

    private fun spawnLogConsumerCoroutine(process: Process) {
        shellScope?.launch(Dispatchers.IO) {
            try {
                process.inputStream.bufferedReader().use { reader ->
                    var line = reader.readLine()
                    while (isActive && line != null) {
                        AppLogger.i("SCRCPY_SERVER", "[scrcpy-server] $line")
                        line = reader.readLine()
                    }
                }
            } catch (_: InterruptedIOException) {
                // Expected during shutdown
            } catch (e: IOException) {
                AppLogger.e("SCRCPY_SERVER", "LogConsumer error: ${e.message}")
            }
        }
    }

    private fun spawnProcessMonitorCoroutine(process: Process) {
        shellScope?.launch(Dispatchers.IO) {
            try {
                val exitCode = process.waitFor()
                if (exitCode != 0 && isRecordingActive.get()) {
                    AppLogger.e("SCRCPY_SERVER", "scrcpy-server crashed with exit code $exitCode")
                    stopCapture()
                } else {
                    AppLogger.i("SCRCPY_SERVER", "scrcpy-server exited normally (code $exitCode)")
                }
            } catch (_: InterruptedException) {
                // Normal cancellation
            }
        }
    }
}
