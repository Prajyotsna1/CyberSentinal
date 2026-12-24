package com.example.scamcallmonitor.media

import android.media.*
import android.os.SystemClock
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder.LITTLE_ENDIAN
import kotlin.math.abs

/** Count actual bytes even when a document provider reports no length. No seekable disk copy. */
internal class AudioFile private constructor() : MediaDataSource() {
    private val pages = ArrayList<ByteArray>()
    private var length = 0
    override fun getSize() = length.toLong()
    override fun close() {
        pages.forEach { it.fill(0) }
        pages.clear()
        length = 0
    }

    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (position !in 0L until length.toLong()) return -1
        var pos = position.toInt()
        val end = pos + minOf(length - pos, size)
        while (pos < end) {
            val start = pos % PAGE
            val n = minOf(PAGE - start, end - pos)
            pages[pos / PAGE].copyInto(buffer, offset + (pos - position.toInt()), start, start + n)
            pos += n
        }
        return end - position.toInt()
    }

    private fun header(position: Int, bytes: Int): ByteBuffer {
        val buffer = ByteArray(bytes)
        require(readAt(position.toLong(), buffer, 0, bytes) == bytes)
        return ByteBuffer.wrap(buffer).order(LITTLE_ENDIAN)
    }

    private fun decode(): Samples {
        val h = header(0, 12)
        return when {
            h.getInt(0) == 0x46464952 && h.getInt(8) == 0x45564157 -> {
                require(h.getInt(4) == length - 8)
                wave()
            }
            h.getInt(4) == 0x70797466 -> aac()
            else -> throw IllegalArgumentException()
        }
    }

    private fun wave(): Samples {
        var pos = 12
        var frameBytes = 0
        var bits = 0
        var floating = false
        var audio: Samples? = null
        var found = false
        while (pos <= length - 8) {
            checkInterrupted()
            val chunk = header(pos, 8)
            pos += 8
            val bytes = chunk.getInt(4)
            require(bytes in 0..length - pos)
            when (chunk.int) {
                0x20746d66 -> { // fmt
                    require(bytes >= 16 && audio == null)
                    val fmt = header(pos, 16)
                    val encoding = fmt.short.toInt() and 0xffff
                    val format = if (encoding == 0xfffe) {
                        require(bytes >= 40 && header(pos + 16, 2).short.toInt() in 22..(bytes - 18))
                        val guid = header(pos + 24, 16).array()
                        require(guid.contentEquals(PCM_GUID) || guid.contentEquals(FLOAT_GUID))
                        guid[0].toInt()
                    } else encoding
                    require(format == 1 || format == 3)
                    floating = format == 3
                    val channels = fmt.short.toInt()
                    val rate = fmt.int
                    frameBytes = fmt.getShort(12).toInt()
                    bits = fmt.getShort(14).toInt()
                    if (floating) require(bits == 32)
                    require(bits in listOf(8, 16, 24, 32) && frameBytes == channels * bits / 8)
                    audio = Samples(rate, channels)
                }
                0x61746164 -> { // data
                    require(audio != null && !found && bytes % frameBytes == 0)
                    require(bytes / frameBytes <= audio.rate * 600)
                    found = true
                    var read = 0
                    val buffer = ByteArray(8192 / frameBytes * frameBytes)
                    try {
                        while (read < bytes) {
                            checkInterrupted()
                            val n = readAt((pos + read).toLong(), buffer, 0, minOf(buffer.size, bytes - read))
                            require(n > 0)
                            audio.append(ByteBuffer.wrap(buffer, 0, n).order(LITTLE_ENDIAN), bits, floating)
                            read += n
                        }
                    } finally {
                        buffer.fill(0)
                    }
                }
            }
            pos += bytes + (bytes and 1)
        }
        require(found)
        return requireNotNull(audio)
    }

    private fun aac(): Samples {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(this)
            require(extractor.trackCount == 1)
            val format = extractor.getTrackFormat(0)
            require(format.getString(MediaFormat.KEY_MIME) == MediaFormat.MIMETYPE_AUDIO_AAC)
            require(format.getLong(MediaFormat.KEY_DURATION) in 1..600_000_000L)
            val audio = Samples(format.getInteger(MediaFormat.KEY_SAMPLE_RATE),
                format.getInteger(MediaFormat.KEY_CHANNEL_COUNT))
            extractor.selectTrack(0)
            val codec = MediaCodec.createDecoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            try {
                codec.configure(format, null, null, 0)
                codec.start()
                val info = MediaCodec.BufferInfo()
                var sentEnd = false
                var lastOutput = SystemClock.elapsedRealtime()
                while (true) {
                    checkInterrupted()
                    require(SystemClock.elapsedRealtime() - lastOutput < 5000)
                    if (!sentEnd) {
                        val index = codec.dequeueInputBuffer(5000)
                        if (index >= 0) {
                            val n = extractor.readSampleData(requireNotNull(codec.getInputBuffer(index)), 0)
                            if (n < 0) {
                                codec.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                sentEnd = true
                            } else {
                                require(extractor.sampleTime <= 600_000_000L)
                                codec.queueInputBuffer(index, 0, n, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                    val out = codec.dequeueOutputBuffer(info, 5000)
                    if (out == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        val output = codec.outputFormat
                        require(output.getInteger(MediaFormat.KEY_SAMPLE_RATE) == audio.rate &&
                            output.getInteger(MediaFormat.KEY_CHANNEL_COUNT) == audio.channels &&
                            output.getInteger(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT) ==
                                AudioFormat.ENCODING_PCM_16BIT)
                    } else if (out >= 0) {
                        try {
                            if (info.size > 0) {
                                audio.append(requireNotNull(codec.getOutputBuffer(out)).order(LITTLE_ENDIAN), 16)
                                lastOutput = SystemClock.elapsedRealtime()
                            }
                        } finally {
                            codec.releaseOutputBuffer(out, false)
                        }
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                    }
                }
                return audio
            } finally {
                codec.release()
            }
        } finally {
            extractor.release()
        }
    }

    companion object {
        const val MAX_BYTES = 50_000_000
        private const val PAGE = 64 * 1024
        private val PCM_GUID = byteArrayOf(1,0,0,0,0,0,16,0,-128,0,0,-86,0,56,-101,113)
        private val FLOAT_GUID = PCM_GUID.clone().apply { this[0] = 3 }

        fun read(input: InputStream): Samples = AudioFile().use { file ->
            while (true) {
                checkInterrupted()
                val offset = file.length % PAGE
                if (offset == 0) file.pages.add(ByteArray(PAGE))
                val n = input.read(file.pages.last(), offset, minOf(PAGE - offset, MAX_BYTES - file.length + 1))
                if (n == -1) break
                require(n > 0 && file.length + n <= MAX_BYTES)
                file.length += n
            }
            file.decode().also { require(it.audible && it.count >= 1600) }
        }
    }
}

/** Downmix and resample using a continuous frame clock across buffer boundaries. */
internal class Samples(val rate: Int, val channels: Int) {
    init { require(rate in 8000..192000 && channels in 1..2) }
    var data = ShortArray(16_000 * 10)
        private set
    var count = 0
        private set
    var audible = false
        private set
    private var phase = 0
    private var frames = 0
    private var total = 0
    private var contributing = 0

    fun append(buffer: ByteBuffer, bits: Int, floating: Boolean = false) {
        require(!floating || bits == 32)
        require(buffer.remaining() % (channels * bits / 8) == 0)
        while (buffer.hasRemaining()) {
            require(++frames <= rate * 600)
            var mixed = 0
            repeat(channels) {
                mixed += when (bits) {
                    8 -> ((buffer.get().toInt() and 255) - 128) shl 8
                    16 -> buffer.short.toInt()
                    24 -> { buffer.get(); buffer.short.toInt() }
                    32 -> if (floating) {
                        val value = buffer.float
                        require(value.isFinite())
                        (value * 32768f).toInt().coerceIn(-32768, 32767)
                    } else buffer.int shr 16
                    else -> throw IllegalArgumentException()
                }
            }
            total += mixed / channels
            contributing++
            phase += 16000
            if (phase >= rate) {
                val sample = total / contributing
                if (abs(sample) > 128) audible = true
                total = 0
                contributing = 0
                while (phase >= rate) {
                    if (count == data.size) {
                        val old = data
                        data = old.copyOf(minOf(old.size * 2, 600 * 16000))
                        old.fill(0)
                    }
                    data[count++] = sample.toShort()
                    phase -= rate
                }
            }
        }
    }
}
