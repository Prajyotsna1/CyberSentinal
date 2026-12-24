/*
 * ScamCallMonitor: Live Cellular Call Audio Capture Prototype
 *
 * Replaces AudioRecordingEngine. Coordinates the capture pipeline directly to
 * LiveAudioConsumer without any media file creation or storage overhead.
 */

package com.example.scamcallmonitor.engine

import android.content.Context
import android.os.ParcelFileDescriptor
import com.example.scamcallmonitor.IShellService
import com.example.scamcallmonitor.consumer.LiveAudioConsumer
import com.example.scamcallmonitor.integrations.scrcpy.ScrcpyAudioCodec
import com.example.scamcallmonitor.integrations.scrcpy.ScrcpyAudioSource
import com.example.scamcallmonitor.integrations.scrcpy.ScrcpyClient
import com.example.scamcallmonitor.integrations.scrcpy.ScrcpyConfig
import com.example.scamcallmonitor.integrations.scrcpy.ServerExtractor
import com.example.scamcallmonitor.utils.AppLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

class LiveAudioCaptureEngine {

    private var scrcpyClient: ScrcpyClient? = null
    private var audioReadPipePfd: ParcelFileDescriptor? = null
    private var audioPipeReadScope: CoroutineScope? = null
    private var audioPipeReadJob: Job? = null
    private var liveConsumer: LiveAudioConsumer? = null

    /**
     * Initializes and starts the live audio stream capture pipeline.
     */
    fun startCapturePipeline(
        context: Context,
        shellService: IShellService,
        codec: ScrcpyAudioCodec = ScrcpyAudioCodec.OPUS,
        source: ScrcpyAudioSource = ScrcpyAudioSource.VOICE_CALL
    ) {
        AppLogger.i("AUDIO_PIPELINE", "Starting live capture pipeline (preferredSource=${source.cliKey}, codec=${codec.cliKey})...")

        // 1. Ensure scrcpy-server is extracted to shared storage
        val serverPath = ScrcpyConfig.getServerPath(context)
        if (!ServerExtractor.ensureServerFile(context, serverPath)) {
            throw IllegalStateException("Failed to extract or verify scrcpy-server binary at $serverPath")
        }

        // 2. Request privileged ShellService to launch scrcpy-server with preferred source, fallback if needed
        var activeSource = source
        var pipePfd = shellService.startRecording(
            activeSource.cliKey,
            codec.cliKey,
            codec.defaultBitRate,
            serverPath,
            true
        )

        if (pipePfd == null && activeSource != ScrcpyAudioSource.VOICE_COMMUNICATION) {
            AppLogger.w("AUDIO_PIPELINE", "Preferred source ${activeSource.cliKey} failed; falling back to mic-voice-communication...")
            activeSource = ScrcpyAudioSource.VOICE_COMMUNICATION
            pipePfd = shellService.startRecording(
                activeSource.cliKey,
                codec.cliKey,
                codec.defaultBitRate,
                serverPath,
                true
            )
        }

        val finalPfd = pipePfd ?: throw IllegalStateException("ShellService returned null ParcelFileDescriptor.")
        audioReadPipePfd = finalPfd

        // 3. Connect ScrcpyClient to LiveAudioConsumer
        val consumer = LiveAudioConsumer(context, codec)
        liveConsumer = consumer

        scrcpyClient = ScrcpyClient(
            inputPfd = pipePfd,
            expectedCodec = codec,
            listener = consumer
        )

        // 4. Start reading binary audio stream on IO coroutine
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        audioPipeReadScope = scope
        audioPipeReadJob = scope.launch {
            try {
                scrcpyClient?.start()
            } catch (e: Exception) {
                AppLogger.w("AUDIO_PIPELINE", "ScrcpyClient reader exited: ${e.message}")
            }
        }
    }

    /**
     * Safely tears down the live capture pipeline.
     */
    fun release(shellService: IShellService?) {
        AppLogger.i("AUDIO_PIPELINE", "Releasing live audio capture engine resources...")

        runCatching { shellService?.stopRecording() }

        runCatching {
            runBlocking {
                withTimeoutOrNull(2000L) {
                    audioPipeReadJob?.join()
                }
            }
        }

        runCatching { scrcpyClient?.stop() }
        runCatching { scrcpyClient?.close() }
        runCatching { audioPipeReadScope?.cancel() }
        runCatching { audioReadPipePfd?.close() }

        scrcpyClient = null
        audioReadPipePfd = null
        audioPipeReadScope = null
        audioPipeReadJob = null
        liveConsumer = null

        AppLogger.i("AUDIO_PIPELINE", "Live audio capture engine released.")
    }
}
