package com.example.scamcallmonitor.pilot

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.example.scamcallmonitor.ScamCallApplication
import com.example.scamcallmonitor.detection.check.Evidence
import com.example.scamcallmonitor.media.SpeechModel
import com.example.scamcallmonitor.media.SpeechDraft
import kotlinx.coroutines.*
import java.io.ByteArrayInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder.LITTLE_ENDIAN

/** Downmix and time-weight each input frame into 100 ms blocks at 16 kHz.
 * Keep the fractional sample across callbacks, including for 44.1 kHz inputs. */
internal class ChannelBuffer {
    private val samples = ShortArray(1600)
    private var size = 0
    private var frequency = 0
    private var ticks = 0
    private var sum = 0L
    fun append(data: ByteBuffer, bits: Int, rate: Int, channels: Int, frames: Int, emit: (ShortArray) -> Unit) {
        require(bits == 16 && rate in 8000..48000 && channels in 1..2)
        // WebRTC can deliver 8 kHz comfort noise before 16 kHz speech.
        // Completed samples already share the 16 kHz output clock. A partial
        // weighted sample, however, can only continue at its original rate.
        require(ticks == 0 || frequency == rate)
        frequency = rate
        require(frames in 1..rate / 10 && frames * 2 * channels == data.remaining())
        val input = data.duplicate().order(LITTLE_ENDIAN)
        while (input.hasRemaining()) {
            var sample = input.short.toInt()
            if (channels == 2) sample = (sample + input.short) / 2
            var remaining = 16000
            while (remaining > 0) {
                val duration = minOf(remaining, rate - ticks)
                sum += sample * duration
                ticks += duration
                remaining -= duration
                if (ticks < rate) continue
                samples[size++] = (sum / rate).toShort()
                sum = 0
                ticks = 0
                if (size == samples.size) {
                    val block = samples.copyOf()
                    size = 0
                    samples.fill(0)
                    emit(block)
                }
            }
        }
    }
    fun reset() {
        samples.fill(0)
        size = 0
        frequency = 0
        ticks = 0
        sum = 0
    }
}

internal enum class Spoken(val code: String, val label: String, val model: SpeechModel) {
    EN("en", "English", SpeechModel.Tiny),
    HI("hi", "हिन्दी", SpeechModel.Hindi),
    MR("mr", "मराठी", SpeechModel.Marathi),
    MIXED("hi-Latn", "Hinglish", SpeechModel.Hindi)
}

internal fun recognizeUtterance(pcm: ShortArray) = decodeWindow(pcm, Spoken.EN).reviewedText()

internal fun decodeWindow(pcm: ShortArray, language: Spoken): SpeechDraft {
    // Reuse the authenticated file reader, including its masking and incomplete-result checks.
    val bytes = pcm.size * 2
    val wav = ByteBuffer.allocate(44 + bytes).order(LITTLE_ENDIAN)
    wav.putInt(0x46464952).putInt(36 + bytes).putInt(0x45564157).putInt(0x20746d66).putInt(16)
        .putShort(1).putShort(1).putInt(16000).putInt(32000).putShort(2).putShort(16)
        .putInt(0x61746164).putInt(bytes)
    wav.asShortBuffer().put(pcm)
    return try {
        val draft = ScamCallApplication.instance.speech.read(ByteArrayInputStream(wav.array()), language.code, language.model)
        require(!draft.incomplete)
        draft
    } finally { wav.array().fill(0) }
}

internal class CallAudio(
    scope: CoroutineScope,
    host: Boolean,
    private val ready: () -> Unit,
    private val heard: () -> Unit,
    private val stop: (Loss) -> Unit,
    private val language: Spoken = Spoken.EN,
    private val retry: () -> Unit,
    verifiedQuiet: () -> Boolean = { false },
    onFinal: (Speech, Evidence, Long) -> Unit = { _, _, _ -> },
    publish: (Warning?, Int, Int) -> Unit
) {
    private val main = Handler(Looper.getMainLooper())
    private val near = ChannelBuffer()
    private val far = ChannelBuffer()
    private val local = ArrayDeque<ShortArray>()
    private val remote = ArrayDeque<ShortArray>()
    private val windows = SpeechWindows()
    private val stream = PilotStream(scope, SystemClock::elapsedRealtime, stop, verifiedQuiet, onFinal, publish)
    val processedSpeech get() = stream.processedSpeech
    val lastVoiceMs get() = stream.lastVoiceMs
    private val expected = (if (host) SECOND_PHRASE else FIRST_PHRASE).lowercase().trimEnd('.')
    private var next = 0L
    val samplePosition get() = next
    private var lastLocalSpeech = 0L
    private var lastRemoteSpeech = 0L

    @Synchronized fun fresh(now: Long) = !closed && verified && now - lastPair in 0..350L &&
        local.size <= 1 && remote.size <= 1

    // Include speech queued during recognition before allowing any action.
    @Synchronized fun clearSince(first: Long, final: Long?): Boolean {
        if (lastLocalSpeech > first || local.any { it.voiced() }) return false
        // Before a decisive final, queued remote speech is the input we want to analyse.
        return final == null || (lastRemoteSpeech <= final && remote.none { it.voiced() })
    }

    private var scheduled = false
    private var lastPair = SystemClock.elapsedRealtime()
    @Volatile private var closed = false
    private var verified = false
    private var matched = false
    private var lastDecodeMs = 0L

    // Discard pending calibration samples before starting a new utterance for detection.
    @Synchronized fun verify() {
        if (closed || verified || !matched) return
        verified = true
        discardBuffers()
    }

    @Synchronized private fun append(pcm: ShortArray, eligible: Boolean, end: Long): SpeechWindows.Window? {
        if (closed || eligible != verified || (!eligible && matched)) return null
        // Two consecutive reads must fit in the queue budget. When the device
        // is busy, retain the entire utterance and give the final read priority.
        return windows.append(pcm, end, streaming = eligible && lastDecodeMs < 1000)
    }

    @Synchronized private fun accept(window: SpeechWindows.Window, result: SpeechDraft, eligible: Boolean): Speech? {
        if (closed || eligible != verified) return null
        val final = windows.accept(window, result) ?: return null
        if (eligible) return final
        val phrase = final.text.lowercase().replace(Regex("""[^\p{L}\p{N}]+"""), " ").trim()
        if (phrase == expected) {
            matched = true
            main.post { if (!closed && !verified) heard() }
        } else {
            // The peer can now repeat without speaking over a pending decode.
            main.post { if (!closed && !verified) retry() }
        }
        return null
    }

    @Synchronized fun samples(mine: Boolean, bytes: ByteBuffer, bits: Int, rate: Int, channels: Int, frames: Int) {
        if (closed) return
        val origin = if (mine) near else far
        val queue = if (mine) local else remote
        try {
            origin.append(bytes, bits, rate, channels, frames) { block ->
                if (queue.size >= 5) {
                    block.fill(0)
                    error("Audio skew")
                }
                queue.addLast(block)
            }
            if (!scheduled && local.isNotEmpty() && remote.isNotEmpty()) {
                scheduled = true
                main.post(::drain)
            }
        } catch (_: RuntimeException) {
            closed = true
            main.post { stop(Loss.ONE_SIDE) }
        }
    }

    // Take ownership under the recorder lock. Never make UI, permission or
    // Telecom calls while a WebRTC capture/playout callback needs that lock.
    @Synchronized private fun takePair(): AudioPair? {
        if (closed || local.isEmpty() || remote.isEmpty()) {
            scheduled = false
            return null
        }
        val first = next
        next += 1600
        val eligible = verified
        if (eligible) {
            if (local.first().voiced()) lastLocalSpeech = next
            if (remote.first().voiced()) lastRemoteSpeech = next
        }
        return AudioPair(first, local.removeFirst(), remote.removeFirst()) { pcm ->
            val window = append(pcm, eligible, first + pcm.size) ?: return@AudioPair null
            try {
                val started = SystemClock.elapsedRealtime()
                val result = runInterruptible { decodeWindow(window.pcm, if (eligible) language else Spoken.EN) }
                lastDecodeMs = SystemClock.elapsedRealtime() - started
                accept(window, result, eligible)
            } finally { window.pcm.fill(0) }
        }
    }

    private fun drain() {
        while (true) {
            val pair = takePair() ?: return
            lastPair = SystemClock.elapsedRealtime()
            if (pair.first == 0L) ready()
            stream.offer(pair)
        }
    }

    fun tick() {
        if (SystemClock.elapsedRealtime() - lastPair >= 1500) stop(Loss.GAP) else stream.tick()
    }
    fun dismiss() = stream.dismiss()
    @Synchronized fun close() {
        closed = true
        stream.close()
        discardBuffers()
    }
    private fun discardBuffers() {
        windows.reset()
        near.reset()
        far.reset()
        for (queue in listOf(local, remote)) {
            queue.forEach { it.fill(0) }
            queue.clear()
        }
    }
}
