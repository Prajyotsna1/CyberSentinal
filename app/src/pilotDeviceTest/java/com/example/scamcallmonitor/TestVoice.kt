package com.example.scamcallmonitor

import android.content.res.AssetManager
import android.media.AudioFormat
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import com.example.scamcallmonitor.media.AudioFile
import org.webrtc.audio.JavaAudioDeviceModule
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** The recorder's input is overwritten in full, including silence between fixtures. */
internal class TestVoice(private val assets: AssetManager) : JavaAudioDeviceModule.AudioBufferCallback {
    private var data = ShortArray(0)
    private var at = 0
    private var finishedAt = 0L
    private var captured = 0L

    @Synchronized fun capturedFrames() = captured

    // Count from actual capture completion. Don't send a second calibration
    // phrase while the other endpoint can still be decoding the first one.
    @Synchronized fun canRepeat(requested: Boolean = false) = data.isEmpty() ||
        (finishedAt != 0L && (requested || SystemClock.elapsedRealtime() - finishedAt >= 2000))

    fun say(file: String) {
        val source = if (file == "near-repeat.wav") InstrumentationRegistry.getInstrumentation().context.assets else assets
        val clip = source.open(if (file == "near-repeat.wav") file else "exercise/$file").use(AudioFile::read)
        synchronized(this) {
            data.fill(0)
            data = clip.data.copyOf(clip.count)
            clip.data.fill(0)
            finishedAt = 0
            at = 0
        }
    }

    @Synchronized override fun onBuffer(buffer: ByteBuffer, format: Int, channels: Int, rate: Int,
                                       bytes: Int, timestamp: Long): Long {
        val output = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        output.clear()
        while (output.hasRemaining()) output.put(0)
        if (format != AudioFormat.ENCODING_PCM_16BIT || rate != 16000 || channels !in 1..2)
            return timestamp
        val frames = bytes / (channels * 2)
        captured += frames
        if (at >= data.size) return timestamp
        output.clear()
        repeat(minOf(frames, data.size - at)) {
            val sample = data[at++]
            repeat(channels) { output.putShort(sample) }
        }
        if (at == data.size) finishedAt = SystemClock.elapsedRealtime()
        return timestamp
    }

    @Synchronized fun clear() {
        data.fill(0)
        data = ShortArray(0)
        captured = 0
        at = 0
        finishedAt = 0
    }
}
