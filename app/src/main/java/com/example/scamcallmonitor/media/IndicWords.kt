package com.example.scamcallmonitor.media

import android.content.res.AssetManager
import kotlin.math.abs

/** Short-file fallback for otherwise unreadable Hindi, Marathi or mixed recordings. */
internal object IndicWords {
    init { System.loadLibrary("cs_media") }

    private external fun infer(samples: ShortArray, count: Int, model: ByteArray, classes: Int, thread: Thread): IntArray?

    private class Model(assets: AssetManager, stem: String, classes: Int, suffix: String) {
        val vocabulary = assets.open("$stem.txt").bufferedReader().use { it.readLines() }.also {
            require(it.size == classes && it.first() == "<other>")
        }
        private val weights = assets.open("$stem$suffix.dat").use { it.readBytes() }

        fun recognize(data: ShortArray, count: Int): WordSequence? {
            checkInterrupted()
            val frames = infer(data, count, weights, vocabulary.size, Thread.currentThread()) ?: return null
            return try {
                checkInterrupted()
                WordSequence.match(frames, vocabulary)
            } finally {
                frames.fill(0)
            }
        }
    }

    fun read(samples: Samples, assets: AssetManager, verify: Boolean = false, initial: CtcReading? = null): SpeechDraft? {
        if (samples.count !in 16_000..30 * 16_000) return null
        // Use the file's original sample rate, before Samples resampled to 16 kHz.
        // Verification is available to both file readers, never to live call analysis.
        val suffix = if (samples.rate == 8000) "-8k" else ""
        val original = Model(assets, "indic-words", 252, suffix)
        val words = original.recognize(samples.data, samples.count) ?: return null
        val duration = samples.count / 160
        val partial = words.guarded(words.partial(duration), initial)
        if (!verify || duration > 600) return partial

        // A second network has a different seed, utterances, vocabulary and silence labels.
        // Recheck its entire reading with windows shifted by half a frame.
        val check = Model(assets, "indic-check", 305, suffix)
        require(check.vocabulary.take(original.vocabulary.size) == original.vocabulary)
        val candidate = check.recognize(samples.data, samples.count) ?: return partial
        fun shifted(offset: Int): WordSequence? {
            val data = ShortArray(samples.count + offset)
            return try {
                samples.data.copyInto(data, offset, 0, samples.count)
                check.recognize(data, data.size)
            } finally {
                data.fill(0)
            }
        }
        val repeat = shifted(160) ?: return partial
        if (samples.rate == 8000) {
            // Repeated samples can make boundary scores sensitive to the grid.
            // Check four phases. Every sustained ID must agree, even on a pass
            // that falls short of the word confidence threshold.
            val phases = listOf(80 to (shifted(80) ?: return partial), 160 to repeat,
                240 to (shifted(240) ?: return partial))
            val complete = candidate.narrowReading(words, phases, original.vocabulary, samples.data, samples.count)
            return complete?.let { candidate.guarded(it, initial) } ?: partial
        }
        val complete = candidate.confirm(words, repeat, original.vocabulary, samples.data, samples.count)
        return complete?.let { candidate.guarded(it, initial) } ?: partial
    }
}

internal class WordSequence private constructor(
    private val words: List<SpeechSpan>, private val meanScore: Int, private val sustained: List<Int>
) {
    fun guarded(draft: SpeechDraft, initial: CtcReading?): SpeechDraft? =
        if (initial == null) draft else initial.checkFallback(draft, words)

    companion object {
        // An ID and a score in thousandths every 20 ms. Never select a transcription
        // using a risk score, a filename or an expected sentence.
        fun match(pairs: IntArray, vocabulary: List<String>): WordSequence? {
            val frames = pairs.size / 2
            val words = mutableListOf<SpeechSpan>()
            val sustained = mutableListOf<Int>()
            var matched = 0
            var confidence = 0
            var start = 0
            while (start < frames) {
                val id = pairs[2 * start]
                var end = start
                var score = 0
                while (end < frames && pairs[2 * end] == id) {
                    score += pairs[2 * end + 1]
                    end++
                }
                val length = end - start
                if (id > 0 && length >= 5) sustained.add(id)
                if (id > 0 && length >= 5 && score >= 850 * length) {
                    words.add(SpeechSpan(start * 2, end * 2, vocabulary[id]))
                    matched += length
                    confidence += score
                }
                start = end
            }
            if (matched * 100 < frames * 65 || confidence < 920 * matched ||
                words.distinctBy { it.text }.size < 4) return null
            return WordSequence(words, confidence / matched, sustained)
        }

        fun decode(pairs: IntArray, vocabulary: List<String>, duration: Int): SpeechDraft? =
            match(pairs, vocabulary)?.partial(duration)
    }

    fun narrowReading(original: WordSequence, phases: List<Pair<Int, WordSequence>>, common: List<String>,
                      pcm: ShortArray, count: Int): SpeechDraft? {
        if (phases.map { it.first } != listOf(80, 160, 240) || sustained.size != words.size ||
            phases.any { it.second.sustained != sustained }) return null
        // The unshifted reading and at least two more full readings must pass
        // the same acoustic, timing and speech coverage gates independently.
        val valid = phases.mapNotNull { (offset, other) ->
            confirm(original, other, common, pcm, count, (offset + 80) / 160)
        }
        return valid.firstOrNull()?.takeIf { valid.size >= 2 }
    }

    /**
     * Require the same ordered words on both grids and the original network to
     * agree on every shared word. Only one out-of-vocabulary word may be added,
     * and only where the original recognizer left a gap. Time units are 10 ms.
     */
    fun confirm(original: WordSequence, shifted: WordSequence, common: List<String>,
                pcm: ShortArray, count: Int, shiftCs: Int = 1): SpeechDraft? {
        if (words.size < 5 || words.size > original.words.size + 1 ||
            minOf(meanScore, shifted.meanScore, original.meanScore) < 950 ||
            words.size != shifted.words.size || count !in 16_000..96_000) return null
        fun overlaps(a: SpeechSpan, b: SpeechSpan): Boolean =
            (minOf(a.end, b.end) - maxOf(a.start, b.start)) * 2 >= minOf(a.end - a.start, b.end - b.start)

        val shared = words.filter { it.text in common }
        if (shared.size != original.words.size || shared.zip(original.words).any { (a, b) ->
                a.text != b.text || !overlaps(a, b)
            }) return null
        for ((word, repeat) in words.zip(shifted.words)) {
            if (word.text != repeat.text || abs(word.start - repeat.start + shiftCs) > 6 ||
                abs(word.end - repeat.end + shiftCs) > 6) return null
            if (word.text !in common && (word.end - word.start < 20 ||
                    original.words.any { overlaps(it, word) })) return null
        }

        // A confident run can still omit speech. Check every 10 ms of the
        // original signal, including its edges. Allow only a small boundary
        // tolerance around matched words. Never bridge a long silent pause.
        val duration = count / 160
        if (words.first().start > 50 || duration - words.last().end > 50 ||
            words.zipWithNext().any { (a, b) -> b.start - a.end > 80 }) return null
        fun covered(spans: List<SpeechSpan>, offset: Int): Boolean {
            val voiced = IntArray(spans.size)
            var active = 0
            var missing = 0
            var totalMissing = 0
            for (start in 0 until count step 160) {
                var energy = 0L
                for (i in start until minOf(start + 160, count)) {
                    val x = pcm[i].toLong()
                    energy += x * x
                }
                val time = start / 160 + offset
                val voice = energy > 160L * 256 * 256
                if (voice) {
                    active++
                    val index = spans.indexOfFirst { time in it.start until it.end }
                    if (index >= 0) voiced[index]++
                }
                if (voice && spans.none { time in it.start - 2 until it.end + 2 }) {
                    if (++missing > 4 || ++totalMissing > 6) return false
                } else missing = 0
            }
            return active * 2 >= duration && voiced.all { it >= 4 }
        }
        if (!covered(words, 0) || !covered(shifted.words, shiftCs)) return null
        return draft(duration, partial = false)
    }

    fun partial(duration: Int) = draft(duration, partial = true)

    private fun draft(duration: Int, partial: Boolean): SpeechDraft {
        val groups = mutableListOf<SpeechSpan>()
        for (word in words) {
            val last = groups.lastOrNull()
            if (last == null || word.start - last.end >= 30) {
                groups.add(word)
            } else {
                val join = if (partial && word.start - last.end >= 16) " … " else " "
                groups[groups.lastIndex] = SpeechSpan(last.start, word.end, last.text + join + word.text)
            }
        }
        val masked = MediaText.mask(groups.joinToString("\n") { it.text }).split('\n')
        return SpeechDraft(groups.mapIndexed { i, span -> span.copy(text = masked[i]) }, duration, partialWords = partial)
    }
}
