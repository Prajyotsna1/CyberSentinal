package com.example.scamcallmonitor

import android.content.res.AssetManager
import android.media.AudioFormat
import com.example.scamcallmonitor.media.AudioFile
import org.webrtc.audio.JavaAudioDeviceModule
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** The recorder's input is overwritten in full, including silence between fixtures. */
internal class TestVoice(private val assets: AssetManager) : JavaAudioDeviceModule.AudioBufferCallback {
    private var data = ShortArray(0)
    private var at = 0L

    fun say(file: String) {
        val clip = assets.open(file).use(AudioFile::read)
        synchronized(this) {
            data.fill(0)
            data = clip.data.copyOf(clip.count)
            clip.data.fill(0)
            at = 0
        }
    }

    @Synchronized override fun onBuffer(buffer: ByteBuffer, format: Int, channels: Int, rate: Int,
                                       bytes: Int, timestamp: Long): Long {
        val output = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        output.clear()
        while (output.hasRemaining()) output.put(0)
        if (format != AudioFormat.ENCODING_PCM_16BIT || rate <= 0) return timestamp
        output.clear()
        repeat(bytes / (channels * 2)) {
            val index = (at / rate).toInt()
            val sample = data.getOrNull(index) ?: 0.toShort()
            repeat(channels) { output.putShort(sample) }
            at += 16000
        }
        return timestamp
    }

    @Synchronized fun clear() { data.fill(0) }
}
