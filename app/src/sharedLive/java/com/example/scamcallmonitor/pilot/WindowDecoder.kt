package com.example.scamcallmonitor.pilot

import android.os.PowerManager
import com.example.scamcallmonitor.ScamCallApplication
import com.example.scamcallmonitor.media.*
import java.io.ByteArrayInputStream
import java.io.InterruptedIOException
import java.nio.ByteBuffer
import java.nio.ByteOrder.LITTLE_ENDIAN

internal enum class Spoken(val code: String, val label: String, val model: SpeechModel) {
    EN("en", "English", SpeechModel.Tiny),
    HI("hi", "हिन्दी", SpeechModel.Hindi),
    MR("mr", "मराठी", SpeechModel.Marathi),
    MIXED("hi-Latn", "Hinglish", SpeechModel.Hindi)
}

// A speculative decode must leave time for a final read in the same two-second queue.
internal fun allowPreview(lastMs: Long, saving: Boolean, thermal: Int) =
    lastMs in 0 until 1000 && !saving && thermal < PowerManager.THERMAL_STATUS_MODERATE

/** One owner per call, including calibration. Only a single stream worker can decode. */
internal class WindowDecoder(private val packs: SpeechPack = ScamCallApplication.instance.speech) : AutoCloseable {
    private val revision = packs.revision.value
    @Volatile private var tiny: FileSpeech.Model? = null
    @Volatile private var closed = false
    private var lastMs: Long? = null
    private val power by lazy { ScamCallApplication.instance.getSystemService(PowerManager::class.java) }
    val current get() = !closed && revision == packs.revision.value

    // Run on a worker. A close during loading must also release the arriving model.
    fun prepare() {
        check(current)
        if (tiny != null) return
        val opened = packs.openTiny()
        synchronized(this) {
            if (current && tiny == null) tiny = opened else opened.close()
            check(current)
        }
    }

    // Queried only when a provisional read is due, never on each audio callback.
    fun preview(samples: Int): Boolean {
        // With no timing history, prioritize the first short turn's endpoint.
        val elapsed = lastMs ?: if (samples >= 6 * 16000) 0L else return false
        return current && elapsed < 1000 && allowPreview(elapsed, power.isPowerSaveMode, power.currentThermalStatus)
    }

    fun decode(pcm: ShortArray, language: Spoken): SpeechDraft = try {
        read(pcm, language)
    } catch (e: InterruptedIOException) {
        // Translate the file reader's interrupt into runInterruptible's cancellation signal.
        if (Thread.currentThread().isInterrupted) throw InterruptedException()
        throw e
    }

    private fun read(pcm: ShortArray, language: Spoken): SpeechDraft {
        check(current)
        val started = System.nanoTime()
        val draft = if (language == Spoken.EN) {
            prepare()
            FileSpeech.english(checkNotNull(tiny), pcm)
        } else decodeWindow(pcm, language)
        lastMs = (System.nanoTime() - started) / 1_000_000
        check(current)
        if (draft.incomplete) throw IncompleteSpeech()
        return draft
    }

    @Synchronized override fun close() {
        closed = true
        tiny?.close()
        tiny = null
    }
}

internal fun recognizeUtterance(pcm: ShortArray) = decodeWindow(pcm, Spoken.EN).reviewedText()

// Reference file path for fixtures and the independent Indic readers.
internal fun decodeWindow(pcm: ShortArray, language: Spoken): SpeechDraft {
    val bytes = pcm.size * 2
    val wav = ByteBuffer.allocate(44 + bytes).order(LITTLE_ENDIAN)
    wav.putInt(0x46464952).putInt(36 + bytes).putInt(0x45564157).putInt(0x20746d66).putInt(16)
        .putShort(1).putShort(1).putInt(16000).putInt(32000).putShort(2).putShort(16)
        .putInt(0x61746164).putInt(bytes)
    wav.asShortBuffer().put(pcm)
    return try {
        val draft = ScamCallApplication.instance.speech.read(ByteArrayInputStream(wav.array()), language.code, language.model)
        if (draft.incomplete) throw IncompleteSpeech()
        draft
    } finally { wav.array().fill(0) }
}
