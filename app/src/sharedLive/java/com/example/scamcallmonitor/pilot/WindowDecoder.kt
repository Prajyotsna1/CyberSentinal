package com.example.scamcallmonitor.pilot

import com.example.scamcallmonitor.ScamCallApplication
import com.example.scamcallmonitor.media.SpeechDraft
import com.example.scamcallmonitor.media.SpeechModel
import java.io.ByteArrayInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder.LITTLE_ENDIAN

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
