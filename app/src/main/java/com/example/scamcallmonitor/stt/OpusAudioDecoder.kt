/*
 * ScamCallMonitor: Live Cellular Call Speech-to-Text Pipeline
 */

package com.example.scamcallmonitor.stt

import android.media.MediaCodec
import android.media.MediaFormat
import com.example.scamcallmonitor.utils.AppLogger
import java.io.Closeable
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Decodes streaming Opus packets from scrcpy into uncompressed 16-bit PCM (48kHz)
 * using Android's native hardware/platform MediaCodec Opus decoder.
 */
class OpusAudioDecoder(
    private val sampleRate: Int = 48000,
    private val channelCount: Int = 2,
    private val onPcmDecoded: (ByteArray, Int) -> Unit
) : Closeable {

    private var decoder: MediaCodec? = null
    private var isConfigured = false
    private var resolvedChannels = channelCount
    private val bufferInfo = MediaCodec.BufferInfo()

    /**
     * Initializes the MediaCodec Opus decoder with Codec-Specific Data (CSD).
     */
    fun initializeWithCsd(csd0Bytes: ByteArray) {
        if (isConfigured) return

        try {
            AppLogger.i("AUDIO_DECODER", "Initializing MediaCodec Opus decoder (sampleRate=$sampleRate, channels=$channelCount)...")
            val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_OPUS, sampleRate, channelCount).apply {
                setByteBuffer("csd-0", ByteBuffer.wrap(csd0Bytes))

                // CSD-1: nanosecond pre-skip (64-bit int)
                val csd1 = ByteBuffer.allocate(8).order(ByteOrder.nativeOrder())
                csd1.putLong(0L)
                csd1.flip()
                setByteBuffer("csd-1", csd1)

                // CSD-2: nanosecond seek pre-roll (64-bit int: 80ms)
                val csd2 = ByteBuffer.allocate(8).order(ByteOrder.nativeOrder())
                csd2.putLong(80_000_000L)
                csd2.flip()
                setByteBuffer("csd-2", csd2)
            }

            val codec = MediaCodec.createDecoderByType(MediaFormat.MIMETYPE_AUDIO_OPUS)
            codec.configure(format, null, null, 0)
            codec.start()
            decoder = codec
            isConfigured = true
            AppLogger.i("AUDIO_DECODER", "MediaCodec Opus decoder started successfully.")
        } catch (e: Exception) {
            AppLogger.e("AUDIO_DECODER", "Failed to start MediaCodec Opus decoder: ${e.message}", e)
        }
    }

    /**
     * Feeds an incoming Opus packet to the decoder and extracts decoded PCM bytes.
     */
    fun decodePacket(opusData: ByteArray, ptsUs: Long) {
        val codec = decoder ?: return
        if (!isConfigured) return

        try {
            val inIndex = codec.dequeueInputBuffer(10_000L)
            if (inIndex >= 0) {
                val inBuffer = codec.getInputBuffer(inIndex)
                if (inBuffer != null) {
                    inBuffer.clear()
                    inBuffer.put(opusData)
                    codec.queueInputBuffer(inIndex, 0, opusData.size, ptsUs, 0)
                }
            }

            drainDecodedPcm()
        } catch (e: Exception) {
            AppLogger.e("AUDIO_DECODER", "Error decoding audio packet: ${e.message}", e)
        }
    }

    private fun drainDecodedPcm() {
        val codec = decoder ?: return

        var outIndex = codec.dequeueOutputBuffer(bufferInfo, 0L)
        while (outIndex != MediaCodec.INFO_TRY_AGAIN_LATER) {
            when (outIndex) {
                MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    val newFormat = codec.outputFormat
                    val newChannels = newFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT, resolvedChannels)
                    val newSampleRate = newFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE, sampleRate)
                    resolvedChannels = newChannels
                    AppLogger.i("AUDIO_DECODER", "MediaCodec format resolved: sampleRate=$newSampleRate, channels=$newChannels")
                }
                MediaCodec.INFO_OUTPUT_BUFFERS_CHANGED -> {
                    // Deprecated but harmless
                }
                else -> {
                    if (outIndex >= 0) {
                        val outBuffer = codec.getOutputBuffer(outIndex)
                        if (outBuffer != null && bufferInfo.size > 0) {
                            outBuffer.position(bufferInfo.offset)
                            outBuffer.limit(bufferInfo.offset + bufferInfo.size)

                            val pcmChunk = ByteArray(bufferInfo.size)
                            outBuffer.get(pcmChunk)
                            onPcmDecoded(pcmChunk, resolvedChannels)
                        }
                        codec.releaseOutputBuffer(outIndex, false)
                    }
                }
            }
            outIndex = codec.dequeueOutputBuffer(bufferInfo, 0L)
        }
    }

    override fun close() {
        AppLogger.i("AUDIO_DECODER", "Releasing MediaCodec Opus decoder...")
        runCatching {
            decoder?.stop()
        }
        runCatching {
            decoder?.release()
        }
        decoder = null
        isConfigured = false
    }
}
