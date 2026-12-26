package com.example.scamcallmonitor.pilot

import com.example.scamcallmonitor.media.SpeechDraft
import com.example.scamcallmonitor.media.SpeechSpan
import kotlin.math.abs

internal fun ShortArray.voiced() = count { abs(it.toInt()) > 200 } >= 32

/**
 * The worker sees 100 ms of mono PCM per step. Re-decode growing windows while the speaker
 * is talking. Only silence or an independently repeated, complete timed sentence can finalize.
 * A speculative reading is never sent to the detector, displayed, or written out.
 */
internal class SpeechWindows {
    class Window(val pcm: ShortArray, val endpoint: Boolean, val first: Long)

    private val data = ShortArray(8 * 16000)
    private var length = 0
    private var quiet = 0
    private var voice = 0
    private var nextDecode = 40000
    private var previous: List<SpeechSpan> = emptyList()

    fun append(block: ShortArray, end: Long, streaming: Boolean): Window? {
        require(block.size == 1600)
        val voiced = block.voiced()
        when {
            voiced -> { voice++; quiet = 0 }
            voice == 0 -> {
                // Keep a 100 ms lead-in for weak initial sounds, including negatives.
                block.copyInto(data)
                length = block.size
                return null
            }
            else -> quiet++
        }
        check(length + block.size <= data.size)
        block.copyInto(data, length)
        length += block.size
        // Four quiet blocks can fit inside an ordinary pause between
        // clauses. Keep the context for one more block before finalizing.
        val finished = quiet >= 5
        if (finished && voice < 2) {
            reset()
            return null
        }
        if (!finished && length < nextDecode) return null
        // A check that fell in a pause must not run on the first syllable
        // of the next clause. Keep the full context for the next scheduled
        // check or the endpoint, whichever comes first.
        nextDecode = length + 24000
        if (!finished && (!streaming || !voiced)) return null
        return Window(data.copyOf(length), finished, end - length)
    }

    fun accept(window: Window, draft: SpeechDraft): Speech? {
        require(!draft.incomplete)
        if (window.endpoint) {
            val result = Speech(window.first, window.first + length, draft.reviewedText(), true)
            reset()
            return result
        }
        // Keep at least 300 ms of following context. Never split a text span or
        // accept a revised word, a shifted boundary or a still-growing last span.
        val spans = draft.spans
        val matched = previous.zip(spans).takeWhile { (a, b) ->
            a.text == b.text && abs(a.start - b.start) <= 5 && abs(a.end - b.end) <= 5
        }.size
        previous = spans
        val cut = (0 until minOf(matched, spans.lastIndex)).lastOrNull { index ->
            val span = spans[index]
            val remaining = length - span.end * 160
            remaining in 4800..32000 && span.text.trimEnd().lastOrNull() in listOf('.', '!', '?', '।')
        } ?: return null
        val consumed = spans[cut].end * 160
        val text = spans.take(cut + 1).joinToString(" ") { it.text }
        data.copyInto(data, 0, consumed, length)
        length -= consumed
        data.fill(0, length)
        previous = emptyList()
        nextDecode = length + 24000
        voice = 0
        for (offset in 0 until length step 1600) {
            val last = minOf(offset + 1600, length)
            if ((offset until last).count { abs(data[it].toInt()) > 200 } >= 32) voice++
        }
        return Speech(window.first, window.first + consumed, text, true, endpoint = false)
    }

    fun reset() {
        data.fill(0)
        previous = emptyList()
        length = 0
        voice = 0
        quiet = 0
        nextDecode = 40000
    }
}
