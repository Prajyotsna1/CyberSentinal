package com.example.scamcallmonitor.media

import kotlin.math.abs

/** Times are centiseconds on the input clock, including the chunk offset. */
internal data class WordOnset(val time: Int, val confidence: Double)
internal data class WeakNegative(val time: Int, val confidence: Double, val competing: String = "")

private data class Word(val text: String, val span: Int, val index: Int, val onset: WordOnset)

private fun CtcReading.timedWords(): List<Word> {
    val words = mutableListOf<Word>()
    spans.forEachIndexed { span, line ->
        line.text.split(' ').filter(String::isNotBlank).forEachIndexed { index, text ->
            val onset = onsets.getOrNull(words.size) ?: return emptyList()
            words.add(Word(text, span, index, onset))
        }
    }
    return words.takeIf { it.size == onsets.size }.orEmpty()
}

/** A spotter may decode more of the opening than CTC. Check the actual sound
 * interval before accepting a negative at a different word index. */
internal fun CtcReading.checkFallback(draft: SpeechDraft, words: List<SpeechSpan>): SpeechDraft? {
    val candidate = draft.reviewedText()
    val matches = preservesNegatives(candidate, !draft.partialWords)
    val original = timedWords().filter { CtcReading.negative.containsMatchIn(it.text) }
    if (original.isEmpty()) return draft.takeIf { matches }
    val replacements = words.filter { CtcReading.negative.containsMatchIn(it.text) }
    if (original.size == replacements.size && original.zip(replacements).all { (a, b) ->
            a.text == b.text && a.onset.time in b.start - 8..b.end + 8
        }) return draft
    if (matches && original.size > replacements.size && !draft.partialWords &&
        original.drop(1).zip(replacements).all { (a, b) ->
            a.text == b.text && a.onset.time in b.start - 8..b.end + 8
        }) return draft
    // An isolated low-scoring consonant at a sustained word can be a fragment.
    // Keep this disagreement incomplete even if both spotters agreed.
    val fragment = original.singleOrNull() ?: return null
    if (confidence < .60 && fragment.text == "न" && fragment.onset.confidence < .10 &&
        replacements.isEmpty() && words.any { fragment.onset.time in it.start until it.end }) {
        return draft.copy(partialWords = true)
    }
    return null
}

/**
 * Check one uncertain boundary per chunk at most. Never supply a missing
 * negative from the transcript, a classifier result or a language rule.
 */
internal class NegationCheck private constructor(
    private val original: CtcReading, private val negative: String, private val hint: WeakNegative,
    private val next: Word, private val start: Int, private val end: Int
) {
    companion object {
        fun find(original: CtcReading, negative: String, start: Int, end: Int): NegationCheck? {
            if (original.weak.isEmpty() || original.confidence < .70 || original.unknown ||
                original.agreementOnly || end - start < 100) return null
            val words = original.timedWords()
            for (hint in original.weak.sortedByDescending { it.confidence }) {
                if (hint.competing == "ने") {
                    val last = words.lastOrNull() ?: continue
                    if (negative == "नहीं" && end - start >= 144 && last.index > 0 &&
                        hint.time - last.onset.time in 4..40 && last.text.length >= 4 &&
                        last.text.endsWith("ने") && last.text.none(Char::isDigit)) {
                        return NegationCheck(original, negative, hint, last, start, end)
                    }
                    continue
                }
                val i = words.indexOfFirst { it.onset.time > hint.time }
                if (i < 0) continue
                val next = words[i]
                if (next.onset.time - hint.time !in 4..32 || next.onset.confidence < .60 ||
                    next.text.length < 2 || next.text.any(Char::isDigit) || CtcReading.negative.matches(next.text)) continue
                val previous = words.getOrNull(i - 1)
                if (hint.competing == "▁ही" && (negative != "नहीं" || previous?.text != "ही" ||
                        previous.onset.time != hint.time)) continue
                if (previous == null) {
                    if (hint.time - start > 20) continue
                } else if (previous.span != next.span || previous.text.any(Char::isDigit) ||
                    CtcReading.negative.matches(previous.text)) continue
                return NegationCheck(original, negative, hint, next, start, end)
            }
            return null
        }
    }

    private fun confirmation(reading: CtcReading): Double? {
        if (reading.unknown || reading.agreementOnly) return null
        val pair = reading.timedWords().zipWithNext().singleOrNull { (token, following) ->
            token.text == negative && token.span == following.span && following.text == next.text &&
                abs(token.onset.time - hint.time) <= 12 && abs(following.onset.time - next.onset.time) <= 12
        } ?: return null
        return pair.first.onset.confidence
    }

    // At a clipped ending there is no following word. Check the preceding
    // context instead. Never use the windows to fill in a disputed stem.
    private fun ending(decode: (Int, Int, Int) -> CtcReading): CtcReading? {
        val spans = original.spans.toMutableList()
        val line = spans.last()
        val words = line.text.split(' ').filter(String::isNotBlank).toMutableList()
        val stem = words.last().removeSuffix("ने")
        if (CtcReading.negative.containsMatchIn(stem)) return null
        val anchor = words[words.lastIndex - 1]
        val anchorTime = original.onsets[original.onsets.lastIndex - 1].time
        fun endingWords(reading: CtcReading): Pair<String, Double>? {
            val tail = reading.timedWords().takeLast(3)
            if (reading.unknown || tail.size != 3 || tail.first().text != anchor || tail.last().text != negative ||
                abs(tail.first().onset.time - anchorTime) > 12 || tail[1].text.any(Char::isDigit) ||
                CtcReading.negative.containsMatchIn(tail[1].text) ||
                tail.first().span != tail.last().span || abs(tail[1].onset.time - next.onset.time) > 12 ||
                abs(tail.last().onset.time - hint.time) > 8) return null
            return tail[1].text to tail.last().onset.confidence
        }
        val a = endingWords(decode(end - 96, end, 8)) ?: return null
        val b = endingWords(decode(end - 144, end, 20)) ?: return null
        if (minOf(a.second, b.second) < .15 || maxOf(a.second, b.second) < .25) return null
        if (a.first == stem && b.first == stem) {
            words[words.lastIndex] = stem
        } else {
            // A competing weak word needs three aligned negative onsets.
            // Protect strong words, quantities and any other negation.
            if (next.onset.confidence >= .40 || anchor.length < 2 || anchor.any(Char::isDigit) ||
                CtcReading.negative.containsMatchIn(anchor)) return null
            val c = endingWords(decode(end - 120, end, 20)) ?: return null
            val scores = listOf(a.second, b.second, c.second)
            if (scores.any { it < .20 } || scores.count { it >= .30 } < 2) return null
            words[words.lastIndex] = "…"
        }
        words.add(negative)
        spans[spans.lastIndex] = line.copy(text = words.joinToString(" "))
        return CtcReading(spans, original.confidence, unknown = true, agreementOnly = true)
    }

    fun review(decode: (start: Int, end: Int, padding: Int) -> CtcReading): CtcReading? {
        if (hint.competing == "ने") return ending(decode)
        // Offset the CTC frame grid and change the amount of surrounding speech.
        // At a clipped onset no earlier audio exists, so vary the padding instead.
        val a = maxOf(start, next.onset.time - 42)
        val b = maxOf(start, next.onset.time - 34)
        val firstEnd = minOf(end, a + 96)
        val secondEnd = minOf(end, b + 144)
        if (firstEnd - a < 80 || secondEnd - firstEnd < 20) return null
        val first = confirmation(decode(a, firstEnd, if (a == start) 8 else 20)) ?: return null
        if (first < .30) return null
        val second = confirmation(decode(b, secondEnd, 20)) ?: return null
        if (second < .30 || maxOf(first, second) < .45) return null

        val spans = original.spans.toMutableList()
        val line = spans[next.span]
        val words = line.text.split(' ').filter(String::isNotBlank).toMutableList()
        if (hint.competing == "▁ही") words[next.index - 1] = negative else words.add(next.index, negative)
        spans[next.span] = line.copy(start = minOf(line.start, hint.time), text = words.joinToString(" "))
        return CtcReading(spans, original.confidence, unknown = true, agreementOnly = true)
    }
}

/** Recover only speech present on three clocks. Disputed or extra words
 * become visible holes. A disputed number or negative rejects the turn. */
internal fun CtcReading.sharedTurn(second: CtcReading, third: CtcReading): CtcReading? {
    if (confidence !in .50..<.70) return null
    val passes = listOf(this, second, third)
    if (passes.any { it.unknown || it.agreementOnly || it.confidence < .50 }) return null
    val original = timedWords()
    if (original.size < 6 || original.any { it.text == "न" && it.onset.confidence < .50 }) return null
    fun critical(text: String) = text.any(Char::isDigit) || CtcReading.negative.containsMatchIn(text)
    fun gaps(reading: CtcReading) = reading.spans.zipWithNext().filter { (a, b) -> b.start - a.end >= 200 }
        .map { (a, b) -> a.end to b.start }
    val pauses = gaps(this)
    val disputed = mutableSetOf<Int>()
    val extra = mutableSetOf<Int>()
    for (retry in listOf(second, third)) {
        val other = retry.timedWords()
        if (other.size !in original.size..original.size + 1 || gaps(retry).size != pauses.size) return null
        if (pauses.zip(gaps(retry)).any { (a, b) -> abs(a.first - b.first) > 12 ||
                abs(a.second - b.second) > 12 }) return null
        var j = 0
        for ((i, word) in original.withIndex()) {
            val time = word.onset.time
            if (other[j].onset.time < time - 12) {
                if (i == 0 || j > i || other.size == original.size || critical(other[j].text)) return null
                extra += i - 1
                j++
            }
            val match = other[j++]
            if (abs(match.onset.time - time) > 12) return null
            if (word.text != match.text) {
                if (critical(word.text) || critical(match.text)) return null
                disputed += i
            }
        }
        if (j < other.size) {
            if (critical(other[j].text)) return null
            extra += original.lastIndex
        }
    }
    val kept = original.filterIndexed { index, _ -> index !in disputed }
    if (extra.size > 1 || kept.size * 2 < original.size + extra.size || kept.distinctBy { it.text }.size < 4 ||
        kept.any { !it.text.first().isLetterOrDigit() }) return null
    val lines = spans.map { mutableListOf<String>() }
    for ((index, word) in original.withIndex()) {
        val line = lines[word.span]
        line += if (index in disputed) "…" else word.text
        if (index in extra) line += "…"
    }
    if (lines.any { line -> line.none { it != "…" } }) return null
    return CtcReading(spans.mapIndexed { i, span -> span.copy(text = lines[i].joinToString(" ")) },
        confidence, unknown = true, agreementOnly = true)
}
