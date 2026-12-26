package com.example.scamcallmonitor.media

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtException
import ai.onnxruntime.OrtLoggingLevel
import ai.onnxruntime.OrtSession
import android.content.res.AssetManager
import android.os.Build
import android.os.ParcelFileDescriptor
import com.example.scamcallmonitor.detection.TextScamChecker
import java.io.File
import java.nio.FloatBuffer
import java.nio.LongBuffer
import java.nio.channels.FileChannel
import java.security.MessageDigest
import kotlin.math.exp

// API 35 arm64 emulator images can advertise SME2 without SME. ORT 1.32's
// KleidiAI path then executes an unsupported RDSVL instruction (SIGILL).
internal fun disableKleidiAI(sdk: Int, hardware: String) =
    sdk == 35 && (hardware == "ranchu" || hardware == "goldfish")

/** Offline, language-specific CTC. Never use the detector to select a transcription. */
internal object IndicReader {
    init { System.loadLibrary("cs_media") }

    private external fun features(samples: ShortArray, start: Int, count: Int, padding: Int, thread: Thread): FloatArray?
    private const val RATE = 16_000
    private const val MAX_SAMPLES = 18 * RATE

    private fun vocabulary(assets: AssetManager): List<String> {
        val data = assets.open("indic-tokens.txt").use { it.readBytes() }
        val sha = MessageDigest.getInstance("SHA-256").digest(data).joinToString("") { "%02x".format(it) }
        require(sha == "ee60967630213f31951817ac8b402b92ec18cce80718a24a49b388e56672dfb2")
        return data.decodeToString().trimEnd().lines().mapIndexed { index, line ->
            require(line.substringAfterLast(' ').toInt() == index)
            line.substringBeforeLast(' ')
        }.also { require(it.size == 5633 && it.last() == "<blk>") }
    }

    private fun session(env: OrtEnvironment, assets: AssetManager, file: File?, model: SpeechModel,
                        options: OrtSession.SessionOptions): OrtSession {
        if (file != null) return env.createSession(file.absolutePath, options)
        // The self-contained APK carries the two pinned files uncompressed.
        // Mapping avoids allocating a 198 MB byte array in the Java heap.
        assets.openFd(model.fileName).use { fd ->
            require(fd.length == model.bytes)
            // Map once relative to the APK, independently of Android's asset substream offset.
            ParcelFileDescriptor.AutoCloseInputStream(ParcelFileDescriptor.dup(fd.fileDescriptor)).use { input ->
                val data = input.channel.map(FileChannel.MapMode.READ_ONLY, fd.startOffset, fd.length)
                return env.createSession(data, options)
            }
        }
    }

    private fun transcribe(assets: AssetManager, file: File?, model: SpeechModel, audio: Samples,
                           mixed: Boolean = false): List<CtcReading> {
        val env = OrtEnvironment.getEnvironment(OrtLoggingLevel.ORT_LOGGING_LEVEL_ERROR)
        env.setTelemetry(false)
        require(env.version == "1.32.0")
        val words = vocabulary(assets)
        val negative = if (model.language == "mr") "नाही" else "नहीं"
        val negativeIds = words.indices.filter { words[it] == "▁$negative" }
        val parts = mutableListOf<CtcReading>()
        OrtSession.SessionOptions().use { options ->
            if (disableKleidiAI(Build.VERSION.SDK_INT, Build.HARDWARE)) {
                options.addConfigEntry("mlas.disable_kleidiai", "1")
            }
            options.setIntraOpNumThreads(Runtime.getRuntime().availableProcessors().coerceIn(1, 3))
            options.setInterOpNumThreads(1)
            options.setCPUArenaAllocator(false)
            options.setMemoryPatternOptimization(false)
            options.setSessionLogLevel(OrtLoggingLevel.ORT_LOGGING_LEVEL_ERROR)
            checkInterrupted()
            session(env, assets, file, model, options).use { decoder ->
                var start = 0
                while (start < audio.count) {
                    checkInterrupted()
                    val end = boundary(audio, start)
                    val first = decodePart(decoder, env, words, audio.data, start, end, 20,
                        negativeIds = if (mixed) emptyList() else negativeIds)
                    var part = first
                    val check = NegationCheck.find(first, negative, start / 160, end / 160)
                    if (check != null) {
                        val reviewed = check.review { from, to, pad ->
                            decodePart(decoder, env, words, audio.data, from * 160, to * 160, pad)
                        }
                        if (reviewed != null) {
                            parts.add(reviewed)
                            start = end
                            continue
                        }
                    }
                    // A short sequence of spoken letters can be much less certain
                    // than the sentence around it. Keep all retries in this chunk.
                    val short = end - start <= 6 * RATE
                    val split = mixed && short && first.hasSplitLetters
                    if (!mixed && short && first.confidence >= .75 && first.confidence < .85 &&
                        !first.unknown && first.spans.size == 1) {
                        val second = decodePart(decoder, env, words, audio.data, start, end, 8)
                        if (first.sameWords(second)) {
                            val third = decodePart(decoder, env, words, audio.data, start, end, 25, 97)
                            part = first.verifiedReading(second, third) ?: first
                        }
                    } else if (mixed && first.confidence >= .40 && (first.confidence < .90 || split)) {
                        val verify = short && first.confidence >= .75 && first.confidence < .85 &&
                            !first.unknown && first.spans.size == 1 && Hinglish.hasEnglishWord(first.spans.single().text)
                        val margin = if (verify) 25 else 8
                        val second = decodePart(decoder, env, words, audio.data, start, end, margin)
                        part = first.prefer(second)
                        if (part.confidence < .89 || split || verify) {
                            val third = decodePart(decoder, env, words, audio.data, start, end, if (verify) 20 else 25, 97)
                            val confirmed = if (verify) first.confirmedRetry(second, third) else null
                            part = confirmed ?: part.prefer(third)
                            if (part.confidence < .70) part = first.agreedWords(second, third) ?: part
                        }
                    }
                    // Repeating 8 kHz samples creates mirrored high frequencies. Recheck
                    // an unreadable chunk only. Keep every usable original reading.
                    if (!mixed && audio.rate == 8000 && part.confidence in .60..<.70 && !part.unknown) {
                        val narrow = NarrowBand.interpolate(audio.data, start, end - start)
                        try {
                            val retry = decodePart(decoder, env, words, narrow, 0, narrow.size, 20)
                            part = part.acousticRetry(retry, start / 160)
                        } finally {
                            narrow.fill(0)
                        }
                    }
                    // Short conversation turns may start and end in speech. Less artificial
                    // silence changes the feature normalization. Only recover a partial
                    // draft, with stable timing and words shared by both readings.
                    if (!mixed && end - start <= 8 * RATE && part.confidence in .50..<.70 && !part.unknown) {
                        val retry = decodePart(decoder, env, words, audio.data, start, end, 4)
                        if (short) part = part.recoverTurn(retry)
                        if (!part.agreementOnly && part.onsets.size >= 6 && retry.confidence >= .50) {
                            val pad = if (part.spans.size > 1 && part.confidence >= .55) 8 else 25
                            val third = decodePart(decoder, env, words, audio.data, start, end, pad)
                            part = part.sharedTurn(retry, third) ?: part
                        }
                    }
                    parts.add(part)
                    start = end
                }
            }
        }
        return parts
    }

    private fun decodePart(decoder: OrtSession, env: OrtEnvironment, words: List<String>, samples: ShortArray,
                           start: Int, end: Int, padCs: Int, speed: Int = 100,
                           negativeIds: List<Int> = emptyList()): CtcReading {
        checkInterrupted()
        val count = end - start
        val x = if (speed == 100) {
            features(samples, start, count, padCs * 160, Thread.currentThread())
        } else {
            // Slow slightly with linear interpolation. Keep timestamps on the original clock.
            val slow = ShortArray((count - 1) * 100 / speed + 1) { i ->
                val offset = i * speed
                val n = start + offset / 100
                val rem = offset % 100
                ((samples[n] * (100 - rem) + samples[minOf(n + 1, end - 1)] * rem) / 100).toShort()
            }
            try { features(slow, 0, slow.size, padCs * 160, Thread.currentThread()) }
            finally { slow.fill(0) }
        }
        requireNotNull(x)
        try {
            val frames = (x.size / 80).toLong()
            OnnxTensor.createTensor(env, FloatBuffer.wrap(x), longArrayOf(1, 80, frames)).use { data ->
                OnnxTensor.createTensor(env, LongBuffer.wrap(longArrayOf(frames)), longArrayOf(1)).use { len ->
                    checkInterrupted()
                    decoder.run(mapOf("audio_signal" to data, "length" to len)).use { result ->
                        checkInterrupted()
                        val scores = (result[0] as OnnxTensor).floatBuffer
                        return CtcReading.decode(scores, words, start / 160, end / 160, padCs, speed, negativeIds)
                    }
                }
            }
        } finally {
            x.fill(0f)
        }
    }

    // Prefer a quiet cut, leaving a full second for the following chunk.
    private fun boundary(audio: Samples, start: Int): Int {
        if (audio.count - start <= MAX_SAMPLES) return audio.count
        val end = minOf(start + MAX_SAMPLES, audio.count - RATE)
        val window = RATE / 10
        return (end - window downTo end - 3 * RATE step window).minBy { pos ->
            var energy = 0L
            for (i in pos until pos + window) {
                val x = audio.data[i].toInt()
                energy += x * x
            }
            energy
        } + window / 2
    }

    @Synchronized fun check(assets: AssetManager, file: File?, model: SpeechModel, audio: Samples): Boolean =
        transcribe(assets, file, model, audio).single().spans.joinToString(" ") { it.text }.contains(model.checkPhrase)

    @Synchronized fun read(assets: AssetManager, file: File?, model: SpeechModel, audio: Samples,
                           mixed: Boolean = false): SpeechDraft? {
        val parts = try {
            transcribe(assets, file, model, audio, mixed)
        } catch (_: OrtException) {
            return null
        }
        checkInterrupted()
        // A single word-spotter reading remains partial. Check short, unmixed
        // recordings with both acoustic networks before offering a full draft.
        if (parts.size == 1 && !parts.single().agreementOnly && parts.single().confidence < .85) {
            val verify = !mixed && !parts.single().unknown
            IndicWords.read(audio, assets, verify, parts.single())?.let { return it }
        }
        val spans = parts.filter { it.confidence >= .70 || it.agreementOnly }.flatMap { it.spans }
        if (spans.isEmpty()) return null
        val raw = spans.joinToString("\n") { it.text }
        if (raw.length > TextScamChecker.MAX_CHARS) return null
        val masked = MediaText.mask(raw)
        if (!SpeechQuality.readable(masked, requireNotNull(model.language))) return null
        val lines = masked.split('\n')
        return SpeechDraft(spans.mapIndexed { i, span -> span.copy(text = lines[i]) }, audio.count / 160,
            partialWords = parts.size > 1 || parts.any { it.confidence < .85 || it.unknown || it.agreementOnly })
    }
}

/** One output every 40 ms of decoder input. CTC blanks separate repeated symbols. */
internal data class CtcReading(val spans: List<SpeechSpan>, val confidence: Double, val unknown: Boolean,
                               val agreementOnly: Boolean = false, val onsets: List<WordOnset> = emptyList(),
                               val weak: List<WeakNegative> = emptyList()) {
    fun sameWords(other: CtcReading): Boolean {
        if (unknown || other.unknown || agreementOnly || other.agreementOnly ||
            spans.size != 1 || other.spans.size != 1) return false
        val a = spans.single()
        val b = other.spans.single()
        return a.text == b.text && kotlin.math.abs(a.start - b.start) <= 20 &&
            kotlin.math.abs(a.end - b.end) <= 20
    }

    // Require two full-confidence readings of the original wording. Keep
    // the original clock so a retry cannot remove a gap near the edges.
    fun verifiedReading(second: CtcReading, third: CtcReading): CtcReading? {
        if (confidence < .75 || second.confidence < .85 || third.confidence < .85 ||
            !sameWords(second) || !sameWords(third) ||
            spans.single().text.split(' ').distinct().size < 4) return null
        return copy(confidence = minOf(second.confidence, third.confidence))
    }

    fun preservesNegatives(candidate: String, verified: Boolean = true): Boolean {
        val original = spans.joinToString(" ") { it.text }
        fun positions(text: String) = text.split(Regex("""\s+""")).flatMapIndexed { index, word ->
            negative.findAll(word).map { index to it.value.lowercase() }
        }
        val expected = positions(original)
        if (expected.isEmpty()) return true
        val actual = positions(candidate)
        if (expected == actual) return true
        // A weak CTC onset can consist of only the suffix of the first word.
        // Require the entire suffix in both acoustic passes and a separate
        // intact refusal later on. Never discard the only negative.
        val onset = original.substringBefore(' ')
        val first = candidate.substringBefore(' ')
        return verified && confidence < .60 && spans.size == 1 && spans.single().start < 40 &&
            expected.size > 1 && expected.first().second == onset && onset.length >= 2 &&
            first.length > onset.length && first.endsWith(onset) && actual == expected.drop(1)
    }

    val hasSplitLetters get() = spans.any { splitLetters.containsMatchIn(it.text) }

    // Two retries must agree verbatim. Allow one local syllable split
    // surrounded by unchanged words in a continuous short recording.
    // Do not repair a gap, a missing token or a change to a negative this way.
    fun confirmedRetry(second: CtcReading, third: CtcReading): CtcReading? {
        if (listOf(this, second, third).any {
                it.unknown || it.agreementOnly || it.spans.size != 1 || it.confidence < .75 ||
                    it.spans.single().start >= 200
            }) return null
        val candidate = if (second.confidence >= third.confidence) second else third
        val text = candidate.spans.single().text
        if (candidate.confidence < .85 || second.spans.single().text != third.spans.single().text) return null
        val before = spans.single().text
        if (before == text || text.length * 5 < before.length * 4) return null
        val a = before.split(' ')
        val b = text.split(' ')
        if (b.distinct().size < 5) return null
        val prefix = a.zip(b).takeWhile { (x, y) -> x == y }.size
        val suffix = a.asReversed().zip(b.asReversed()).takeWhile { (x, y) -> x == y }.size
        if (prefix == 0 || suffix == 0 || a.size == b.size ||
            minOf(a.size, b.size) - prefix - suffix != 1) return null
        for (words in listOf(a, b)) {
            if (words.size - prefix - suffix !in 1..3) return null
            val change = words.subList(prefix, words.size - suffix)
            if (change.sumOf { it.length } > 9 || change.any { token ->
                    negative.containsMatchIn(token) || token.any { it.isDigit() }
                }) return null
        }
        return candidate
    }

    // Below the normal threshold, keep only words common to all three passes
    // at the same position. Never align through a missing word or time gap.
    fun agreedWords(second: CtcReading, third: CtcReading): CtcReading? {
        val readings = listOf(this, second, third)
        if (readings.any { it.confidence < .60 || it.confidence >= .70 || it.unknown || it.spans.isEmpty() }) return null
        val words = readings.map { part -> part.spans.flatMap { it.text.split(' ').filter(String::isNotBlank) } }
        val first = words.first()
        if (first.size < 6 || words.any { it.size != first.size }) return null
        val agreed = first.indices.map { i ->
            when {
                words.all { it[i] == first[i] } -> first[i]
                words.any { negative.containsMatchIn(it[i]) } -> return null
                else -> "…"
            }
        }
        val kept = agreed.filterNot { it == "…" }
        if (kept.size * 5 < first.size * 4 || kept.distinct().size < 5) return null
        // Keep the original span boundaries and reject retries that move a gap.
        fun gaps(part: CtcReading): List<Int> {
            val cut = mutableListOf<Int>()
            var count = 0
            part.spans.forEachIndexed { i, span ->
                if (i > 0 && span.start - part.spans[i - 1].end >= 200) cut += count
                count += span.text.split(' ').count(String::isNotBlank)
            }
            return cut
        }
        if (readings.map(::gaps).distinct().size != 1) return null
        var index = 0
        val partial = spans.map { span ->
            val text = span.text.split(' ').filter(String::isNotBlank).joinToString(" ") { agreed[index++] }
            span.copy(text = text)
        }
        return copy(spans = partial, agreementOnly = true)
    }

    fun recoverTurn(retry: CtcReading): CtcReading {
        if (confidence !in .50..<.70 || retry.confidence < .75 || spans.size != 1 ||
            retry.spans.size != 1 || agreementOnly || retry.agreementOnly) return this
        val before = spans.single().text.split(' ').filter(String::isNotBlank)
        val after = retry.spans.single().text.split(' ').filter(String::isNotBlank)
        if (kotlin.math.abs(before.size - after.size) > 1) return this
        val shared = before.intersect(after.toSet())
        if (shared.size < 4 || before.filter { it in shared } != after.filter { it in shared }) return this
        return acousticRetry(retry, 0)
    }

    fun acousticRetry(local: CtcReading, startCs: Int): CtcReading {
        if (confidence !in .50..<.70 || agreementOnly || local.agreementOnly) return this
        val shifted = local.copy(spans = local.spans.map {
            it.copy(start = it.start + startCs, end = it.end + startCs)
        })
        // A clearer rendering may still be wrong. Reject changed negatives, digits
        // and timing boundaries. Keep an uncertain first reading incomplete.
        if (spans.size != shifted.spans.size || spans.isEmpty() || unknown || local.unknown) return this
        var previous = startCs
        var otherPrevious = startCs
        for ((a, b) in spans.zip(shifted.spans)) {
            if (kotlin.math.abs(a.start - b.start) > 20 || kotlin.math.abs(a.end - b.end) > 20 ||
                (a.start - previous >= 200) != (b.start - otherPrevious >= 200) ||
                digits(a.text) != digits(b.text) ||
                negative.findAll(a.text).map { it.value }.toList() !=
                    negative.findAll(b.text).map { it.value }.toList()) return this
            previous = a.end
            otherPrevious = b.end
        }
        val preferred = prefer(shifted)
        if (preferred === this) return this
        return preferred.copy(unknown = true, agreementOnly = true, spans = spans.zip(shifted.spans) { a, b ->
            a.copy(text = b.text)
        })
    }

    fun prefer(other: CtcReading): CtcReading {
        if (other.confidence < .70 || (confidence >= .70 && other.confidence < confidence + .025) ||
            other.unknown) return this
        val before = spans.joinToString(" ") { it.text }
        val after = other.spans.joinToString(" ") { it.text }
        if (after.length * 5 < before.length * 4) return this
        // A confidence boost must not erase a refusal. Never combine fragments
        // from different passes or let a risk score break a tie.
        // Equal counts can hide a negative moving to a different instruction.
        fun negatives(parts: List<SpeechSpan>) = parts.flatMapIndexed { index, span ->
            span.text.split(' ').mapIndexedNotNull { position, word ->
                negative.find(word)?.let { Triple(index, position, it.value.lowercase()) }
            }
        }
        if (!negatives(other.spans).containsAll(negatives(spans))) return this
        return other.copy(unknown = unknown || (before != after && confidence < .85))
    }

    companion object {
        private fun digits(text: String) = text.split(' ').mapIndexedNotNull { index, token ->
            if (token.any(Char::isDigit)) index to token else null
        }
        private val splitLetters = Regex("""(?:^| )(?:ए|ई|ओ|आई|यू|बी|सी|डी|पी|टी|वी|एस) [क-ह](?: |$)""")
        val negative = Regex("""(?i)(?<![\p{L}\p{M}])(?:मत|नहीं|नही|ना|न|नका|नकोस?|नयेत?|नाहीत?|नेवर|डोंट|नॉट|nahin?|nahit|nhi|naka|nakos?|nayet?|na|mat|no|not|don['’]?t|never)(?![\p{L}\p{M}])""")
        fun decode(scores: FloatBuffer, vocabulary: List<String>, start: Int, end: Int,
                   padCs: Int = 20, speed: Int = 100, negativeIds: List<Int> = emptyList()): CtcReading {
            val size = vocabulary.size
            require(size > 1 && scores.remaining() % size == 0 && end > start)
            val spans = mutableListOf<SpeechSpan>()
            val onsets = mutableListOf<WordOnset>()
            val weak = mutableListOf<WeakNegative>()
            val text = StringBuilder()
            var first = 0
            var last = 0
            var previous = -1
            var total = 0.0
            var count = 0
            var unknown = false
            fun flush() {
                if (text.isNotBlank()) spans.add(SpeechSpan(first, last, text.toString().trim()))
                text.clear()
            }
            var frame = 0
            while (scores.hasRemaining()) {
                var id = -1
                var best = Float.NEGATIVE_INFINITY
                for (i in 0 until size) {
                    val score = scores.get()
                    if (score > best) { id = i; best = score }
                }
                require(id >= 0 && best.isFinite())
                val emit = id != previous && id != size - 1
                previous = id
                val time = (start + (frame++ * 4 - padCs) * speed / 100).coerceIn(start, end - 1)
                if (negativeIds.isNotEmpty() && (id == size - 1 || vocabulary[id] == "▁ही" ||
                        (end - time <= 16 && vocabulary[id] == "ने"))) {
                    val score = negativeIds.maxOf { scores.get(scores.position() - size + it) }
                    val probability = exp(score.toDouble())
                    val competing = if (id == size - 1) "" else vocabulary[id]
                    // A blank or a weak Hindi particle can conceal the start of
                    // a negative. This only requests a second acoustic check.
                    val peak = exp(best.toDouble())
                    val check = when (competing) {
                        "▁ही" -> peak < .50 && probability >= .005
                        "ने" -> peak < .30 && probability >= .05
                        else -> (peak < .20 && probability >= .005) || probability >= .05
                    }
                    if (check) {
                        weak.add(WeakNegative(time, probability, competing))
                    }
                }
                if (!emit) continue
                val token = vocabulary[id]
                if (token.startsWith('<')) {
                    unknown = true
                    if (text.isNotEmpty()) text.append(" … ")
                    continue
                }
                if (text.isNotEmpty() && time - last >= 60 && token.startsWith('▁')) flush()
                if (text.isEmpty()) first = time
                if (token != "▁" && (text.isEmpty() || text.last() == ' ' || token.startsWith('▁'))) {
                    onsets.add(WordOnset(time, exp(best.toDouble())))
                }
                text.append(token.replace('▁', ' '))
                last = minOf(end, time + 4)
                total += exp(best.toDouble())
                count++
            }
            flush()
            return CtcReading(spans, if (count > 0) total / count else 0.0, unknown,
                onsets = onsets, weak = weak)
        }
    }
}
