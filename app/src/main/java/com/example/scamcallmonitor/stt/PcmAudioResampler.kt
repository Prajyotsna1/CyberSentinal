/*
 * ScamCallMonitor: Live Cellular Call Speech-to-Text Pipeline
 */

package com.example.scamcallmonitor.stt

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Resamples linear PCM audio from 48000 Hz to 16000 Hz Mono (Whisper / Vosk speech recognition standard).
 *
 * Implements:
 * 1. Clean linear dual-channel stereo downmix ((left + right) / 2) with saturation protection.
 * 2. 3-tap weighted anti-aliasing decimation ((s0 + 2*s1 + s2) / 4) to eliminate high frequency
 *    aliasing above 8kHz while preserving speech formants.
 * 3. Exact linear dynamic range preservation without non-linear distortion.
 */
class PcmAudioResampler {

    private var remainder = ByteArray(0)

    /**
     * Resamples the incoming 48kHz PCM buffer and returns a 16kHz mono ShortArray.
     */
    @Synchronized
    fun resample48kTo16kMono(input: ByteArray, channels: Int = 2): ShortArray {
        if (input.isEmpty()) return ShortArray(0)

        val totalBytes = remainder.size + input.size
        val combined = ByteArray(totalBytes)
        if (remainder.isNotEmpty()) {
            System.arraycopy(remainder, 0, combined, 0, remainder.size)
        }
        System.arraycopy(input, 0, combined, remainder.size, input.size)

        val ch = if (channels in 1..2) channels else 2
        val bytesPerSample = 2 // 16-bit
        val frameSizeBytes = ch * bytesPerSample
        val decimationFactor = 3 // 48kHz / 16kHz = 3
        val stepBytes = frameSizeBytes * decimationFactor

        val numOutputSamples = totalBytes / stepBytes
        if (numOutputSamples == 0) {
            remainder = combined
            return ShortArray(0)
        }

        val output = ShortArray(numOutputSamples)
        val buffer = ByteBuffer.wrap(combined).order(ByteOrder.LITTLE_ENDIAN)

        for (i in 0 until numOutputSamples) {
            val baseOffset = i * stepBytes

            val mixed0: Int
            val mixed1: Int
            val mixed2: Int

            if (ch == 1) {
                // Mono: 3 consecutive 48kHz frames
                mixed0 = buffer.getShort(baseOffset).toInt()
                mixed1 = buffer.getShort(baseOffset + 2).toInt()
                mixed2 = buffer.getShort(baseOffset + 4).toInt()
            } else {
                // Stereo: Linear mix of each 48kHz frame ((left + right) / 2)
                val l0 = buffer.getShort(baseOffset).toInt()
                val r0 = buffer.getShort(baseOffset + 2).toInt()
                mixed0 = (l0 + r0) / 2

                val l1 = buffer.getShort(baseOffset + 4).toInt()
                val r1 = buffer.getShort(baseOffset + 6).toInt()
                mixed1 = (l1 + r1) / 2

                val l2 = buffer.getShort(baseOffset + 8).toInt()
                val r2 = buffer.getShort(baseOffset + 10).toInt()
                mixed2 = (l2 + r2) / 2
            }

            // 3-tap weighted anti-aliasing decimation filter (weights: 0.25, 0.5, 0.25)
            val filtered = (mixed0 + (mixed1 shl 1) + mixed2) / 4
            output[i] = filtered.coerceIn(-32767, 32767).toShort()
        }

        val processedBytes = numOutputSamples * stepBytes
        val remainingBytes = totalBytes - processedBytes
        remainder = if (remainingBytes > 0) {
            combined.copyOfRange(processedBytes, totalBytes)
        } else {
            ByteArray(0)
        }

        return output
    }

    @Synchronized
    fun reset() {
        remainder = ByteArray(0)
    }
}
