package com.example.scamcallmonitor.pilot

import com.example.scamcallmonitor.media.CtcReading
import com.example.scamcallmonitor.media.SpeechDraft
import com.example.scamcallmonitor.media.SpeechSpan
import kotlin.math.abs

private fun ShortArray.voiced(start: Int, end: Int): Boolean {
    var count = 0
    for (i in start until end) if (abs(this[i].toInt()) > 200 && ++count == 32) return true
    return false
}

internal fun ShortArray.voiced() = voiced(0, size)

/**
 * The worker sees 100 ms of mono PCM per step. Keep all uncommitted speech, including
 * negatives. Only silence or an independently repeated, complete timed sentence can
 * finalize. Never turn a storage boundary into an end-of-speech event.
 */
internal class SpeechWindows {
    class Window(val pcm: ShortArray, val endpoint: Boolean, val first: Long)

    // One complete 20 s turn, plus lead-in and endpoint silence, even without previews.
    // Grow only when necessary. Stop explicitly rather than dropping unresolved context.
    private var data = ShortArray(6 * RATE)
    private var length = 0
    private var quiet = 0
    private var voice = 0
    private var nextDecode = FIRST
    private var previous: List<SpeechSpan> = emptyList()

    fun append(block: ShortArray, end: Long, streaming: Boolean) = append(block, end) { streaming }

    fun append(block: ShortArray, end: Long, streaming: (Int) -> Boolean): Window? {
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
        if (length + block.size > LIMIT) incomplete()
        if (length + block.size > data.size) {
            val old = data
            data = old.copyOf(minOf(LIMIT, old.size * 2))
            old.fill(0)
        }
        block.copyInto(data, length)
        length += block.size
        // Four quiet blocks can occur inside a sentence.
        val finished = quiet >= 5
        if (finished && voice < 2) {
            reset()
            return null
        }
        if (!finished) {
            if (length < nextDecode) return null
            // Defer previews in a pause. Back off repeated reads of long, unresolved phrases.
            nextDecode = length + if (length >= 4 * RATE) 3 * RATE else INTERVAL
            if (!voiced || !streaming(length)) return null
        }
        return Window(data.copyOf(length), finished, end - length)
    }

    fun accept(window: Window, draft: SpeechDraft): Speech? {
        require(window.pcm.size == length)
        val spans = draft.spans
        if (draft.incomplete || spans.last().end * 160 > length) incomplete()
        // A dropped or moved negative in a revision can reverse a demand. Keep the
        // original utterance intact while such wording is present and fail closed on loss.
        val prior = negatives(previous)
        val current = negatives(spans)
        if (prior.isNotEmpty() && current.take(prior.size) != prior) incomplete()
        if (window.endpoint) {
            val result = Speech(window.first, window.first + length, draft.reviewedText(), true)
            reset()
            return result
        }
        // Require a trailing span in BOTH readings. The last one is still growing.
        val before = previous
        previous = spans
        if (current.isNotEmpty()) {
            nextDecode = LIMIT + 1 // Preserve the entire turn for the endpoint.
            return null
        }
        // Confirm a new candidate while its end is still inside the two-second
        // freshness budget, even if the previous preview had no punctuation.
        if (spans.dropLast(1).any {
                it.text.trimEnd().lastOrNull() in terminators && length - it.end * 160 <= RATE / 2
            }) nextDecode = length + INTERVAL
        var cut = -1
        for (index in 0 until minOf(before.lastIndex, spans.lastIndex)) {
            val a = before[index]
            val b = spans[index]
            if (a.text != b.text || abs(a.start - b.start) > 5 || abs(a.end - b.end) > 5) break
            val remaining = length - b.end * 160
            if (remaining in 4800..32000 && b.text.trimEnd().lastOrNull() in terminators) cut = index
        }
        if (cut < 0) return null
        val consumed = spans[cut].end * 160
        val text = spans.take(cut + 1).joinToString(" ") { it.text }
        // Advance the sample clock exactly by the committed prefix. Keep the suffix
        // for the next decode, without replaying the committed audio or its evidence.
        data.copyInto(data, 0, consumed, length)
        length -= consumed
        data.fill(0, length, length + consumed)
        previous = emptyList()
        // The uncommitted suffix is already part of the next window.
        nextDecode = FIRST
        voice = 0
        for (offset in 0 until length step 1600) {
            if (data.voiced(offset, minOf(offset + 1600, length))) voice++
        }
        return Speech(window.first, window.first + consumed, text, true, endpoint = false)
    }

    private fun negatives(spans: List<SpeechSpan>): List<Pair<Int, String>> =
        spans.joinToString(" ") { it.text }.split(words).flatMapIndexed { index, word ->
            negative.findAll(word).map { index to it.value.lowercase() }
        }

    private fun incomplete(): Nothing {
        reset()
        throw IncompleteSpeech()
    }

    fun reset() {
        data.fill(0, 0, length)
        previous = emptyList()
        length = 0
        voice = 0
        quiet = 0
        nextDecode = FIRST
    }

    private companion object {
        const val RATE = 16_000
        const val LIMIT = 21 * RATE
        const val FIRST = 40_000
        const val INTERVAL = 24_000
        val terminators = setOf('.', '!', '?', '।')
        val words = Regex("""\s+""")
        val negative = Regex(CtcReading.negative.pattern + """|\b(?:cannot|[a-z]+n['’]t)\b""")
    }
}

private val withdrawal = Regex("""\b(stop|cancel|disable|end) (the )?(analysis|checking|recording|monitoring|scam check)\b|\bi withdraw (my )?consent\b""", RegexOption.IGNORE_CASE)
internal fun withdrawsConsent(text: String) = withdrawal.containsMatchIn(text)
