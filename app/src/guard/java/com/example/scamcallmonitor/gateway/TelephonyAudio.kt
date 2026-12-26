package com.example.scamcallmonitor.gateway

import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.roundToInt

/** Two labeled, timestamped G.711 mu-law tracks. Align the initial offset once.
 * A later gap, duplicate, unbounded skew or backlog invalidates this session. */
internal class TelephonyAudio {
    private class Track {
        val bytes = ByteArray(4800)
        val history = IntArray(16)
        private var initialized = false
        // Half-sample interpolation suppresses spectral images above the telephone band.
        // Both tracks get the same eight-sample delay, including across 100 ms boundaries.
        private val taps = DoubleArray(16) { index ->
            val x = index - 7.5
            sin(PI * x) / (PI * x) * (.5 + .5 * cos(PI * x / 8))
        }.also { kernel ->
            val gain = kernel.sum()
            for (i in kernel.indices) kernel[i] /= gain
        }
        var size = 0
        var start = -1
        fun add(at: Int, packet: ByteBuffer) {
            if (start < 0) start = at
            require(at == start + size / 8 && size + packet.remaining() <= bytes.size)
            val count = packet.remaining()
            packet.get(bytes, size, count)
            size += count
        }
        fun drop(count: Int) {
            require(count in 0..size)
            bytes.copyInto(bytes, 0, count, size)
            size -= count
            bytes.fill(0, size)
            start += count / 8
        }
        private fun pcm(index: Int): Int {
            val x = bytes[index].toInt().inv() and 255
            val magnitude = (((x and 15) * 8 + 132) shl ((x shr 4) and 7)) - 132
            return if (x and 128 == 0) magnitude else -magnitude
        }
        fun pendingSpeech(): Boolean {
            var count = 0
            for (i in 0 until size) if (abs(pcm(i)) > 200 && ++count >= 16) return true
            return false
        }
        fun read(): ShortArray {
            val result = ShortArray(1600)
            repeat(800) { i ->
                val pcm = pcm(i)
                if (!initialized) {
                    history.fill(pcm)
                    initialized = true
                }
                history.copyInto(history, 0, 1)
                history[15] = pcm
                var between = 0.0
                for (k in taps.indices) between += history[k] * taps[k]
                result[i * 2] = history[7].toShort()
                result[i * 2 + 1] = between.roundToInt().coerceIn(-32768, 32767).toShort()
            }
            drop(800)
            return result
        }
    }
    private val tracks = arrayOf(Track(), Track())
    var samples = 0L
        private set
    private var origin = -1
    private var firstAt = -1L

    fun append(bytes: ByteArray, now: Long, emit: (Long, ShortArray, ShortArray) -> Unit) {
        require(bytes.size in 13..805 && (bytes.size - 5) % 8 == 0)
        val packet = ByteBuffer.wrap(bytes)
        val side = packet.get().toInt()
        val at = packet.int
        require(side in 0..1 && at in 0..4_000_000)
        if (firstAt < 0) firstAt = now
        tracks[side].add(at, packet)
        val (near, far) = tracks
        if (near.start < 0 || far.start < 0) return
        if (origin < 0) {
            require(abs(near.start - far.start) <= 300)
            origin = maxOf(near.start, far.start)
        }
        for (t in tracks) if (t.start < origin) t.drop(minOf(t.size, (origin - t.start) * 8))
        while (near.size >= 800 && far.size >= 800) {
            require(near.start == far.start && abs(now - firstAt - samples / 16) < 1500)
            val first = samples
            samples += 1600
            emit(first, near.read(), far.read())
        }
    }

    fun pendingSpeech() = tracks.any { it.pendingSpeech() }

    fun close() = tracks.forEach { it.bytes.fill(0); it.history.fill(0); it.size = 0 }
}
