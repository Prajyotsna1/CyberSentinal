/*
 * ScamCallMonitor: Live Cellular Call Audio Capture Prototype
 * Adapted from ShizuCallRecorder (GPL-3.0)
 */

package com.example.scamcallmonitor.integrations.scrcpy

import android.os.ParcelFileDescriptor
import com.example.scamcallmonitor.utils.AppLogger
import java.io.BufferedInputStream
import java.io.Closeable
import java.io.DataInputStream
import java.io.EOFException
import java.io.FileInputStream
import java.io.IOException

/**
 * Reads and parses the binary audio stream sent by scrcpy-server across the kernel pipe.
 *
 * Stream connection header (once):
 *  - 4 bytes: Codec FourCC (e.g. "opus" 0x6F707573, "aac" 0x00616163)
 *
 * Frame Header (12 bytes per packet):
 *  - 8 bytes: PTS (microseconds, with bits 61-63 as flags: media, config, keyframe)
 *  - 4 bytes: Packet size in bytes
 *  - N bytes: Raw codec payload
 */
class ScrcpyClient(
    private val inputPfd: ParcelFileDescriptor,
    private val expectedCodec: ScrcpyAudioCodec,
    private val listener: AudioPacketListener
) : Closeable {

    companion object {
        private const val MEDIA_PACKET_FLAG     = 1L shl 63
        private const val PACKET_FLAG_CONFIG    = 1L shl 62
        private const val PACKET_FLAG_KEY_FRAME = 1L shl 61
        private const val MAX_PACKET_SIZE       = 1 * 1024 * 1024 // 1 MiB safeguard
    }

    interface AudioPacketListener {
        fun onMetadataReceived(codec: ScrcpyAudioCodec)
        fun onAudioPacket(packet: AudioPacket)
        fun onStreamEnd(error: String?)
    }

    data class AudioPacket(
        val pts: Long,
        val isConfigPacket: Boolean,
        val data: ByteArray
    )

    private data class AudioEnvelope(
        val rawPtsAndFlags: Long,
        val pts: Long,
        val isMedia: Boolean,
        val isConfig: Boolean,
        val isKeyFrame: Boolean,
        val payloadSize: Int
    )

    @Volatile
    private var running = false

    fun start() {
        running = true
        AppLogger.i("SCRCPY_CLIENT", "Starting ScrcpyClient binary stream reader loop...")

        val inputStream = DataInputStream(
            BufferedInputStream(FileInputStream(inputPfd.fileDescriptor))
        )
        try {
            // 1. Read 4-byte Codec FourCC header
            val receivedFourCC = inputStream.readInt()
            val resolvedCodec = ScrcpyAudioCodec.fromFourCC(receivedFourCC)
            AppLogger.i("SCRCPY_CLIENT", "Connected! FourCC=0x${receivedFourCC.toString(16)} (Resolved: ${resolvedCodec.cliKey})")

            listener.onMetadataReceived(resolvedCodec)

            var hasReceivedConfig = false
            while (running) {
                val header = readPacketHeader(inputStream)

                if (!hasReceivedConfig) {
                    if (!header.isConfig) {
                        AppLogger.w("SCRCPY_CLIENT", "First packet is not CONFIG (Flags: isMedia=${header.isMedia}, isConfig=${header.isConfig})")
                    }
                    hasReceivedConfig = true
                }

                if (header.payloadSize <= 0 || header.payloadSize > MAX_PACKET_SIZE) {
                    throw IOException("Invalid packet size ${header.payloadSize} (PTS/Flags: 0x${header.rawPtsAndFlags.toString(16)})")
                }

                val payloadBytes = ByteArray(header.payloadSize)
                inputStream.readFully(payloadBytes)

                listener.onAudioPacket(
                    AudioPacket(
                        pts = header.pts,
                        isConfigPacket = header.isConfig,
                        data = payloadBytes
                    )
                )
            }
        } catch (_: EOFException) {
            AppLogger.i("SCRCPY_CLIENT", "Stream reached EOF; reading completed normally.")
            listener.onStreamEnd(null)
        } catch (e: Exception) {
            if (running) {
                AppLogger.e("SCRCPY_CLIENT", "Stream reader exception: ${e.message}", e)
                listener.onStreamEnd(e.message)
            } else {
                AppLogger.i("SCRCPY_CLIENT", "Stream stopped.")
                listener.onStreamEnd(null)
            }
        } finally {
            runCatching { inputStream.close() }
        }
    }

    fun stop() {
        running = false
    }

    override fun close() {
        stop()
        runCatching { inputPfd.close() }
    }

    private fun readPacketHeader(stream: DataInputStream): AudioEnvelope {
        val ptsAndFlags = stream.readLong()
        val payloadSize = stream.readInt()
        return AudioEnvelope(
            rawPtsAndFlags = ptsAndFlags,
            pts = ptsAndFlags and (MEDIA_PACKET_FLAG or PACKET_FLAG_CONFIG or PACKET_FLAG_KEY_FRAME).inv(),
            isMedia = (ptsAndFlags and MEDIA_PACKET_FLAG) == 0L,
            isConfig = (ptsAndFlags and PACKET_FLAG_CONFIG) != 0L,
            isKeyFrame = (ptsAndFlags and PACKET_FLAG_KEY_FRAME) != 0L,
            payloadSize = payloadSize
        )
    }
}
