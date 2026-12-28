package com.example.scamcallmonitor.media

import android.content.res.AssetManager
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

internal enum class SpeechModel(val bytes: Long, val layers: Int, val sha: String, private val signature: String,
                                val language: String? = null, val checkPhrase: String = "test message") {
    Tiny(77_691_713, 4, "be07e048e1e599ad46341c8d2a135645097a538221678b7acdd1b1919c6e1b21",
        "MEQCIHOQEgBRzo16Qw4Nn9/2yOiB/QIi+wMjs7rsv2tStGUAAiAH9ZyhN0FksvoyzMYdgGudq1nY/sKpxbVAwBX8Vprq9Q=="),
    Base(147_951_465, 6, "60ed5bc3dd14eea856493d334349b405782ddcaf0028d4b5df4088345fba2efe",
        "MEYCIQCDIklZFwLLrE8GWKzMbVJP32swD1epI/tw5wHnjdFDmgIhAMwjOtRDU513ICd+tUmAwJfMMwdfHNbhgI/7Wz4gwYQ4"),
    Hindi(197_595_593, 0, "915c71e04dd7e5378a4057fdebb252b3a587188e4e99db6d7ce0909ad5ad05fa",
        "MEQCIGBJVZVTOdA1zyuDUB1gAd8iGunxDWC8FI4XQ98cqwRrAiBUlLJzY4T9EEdAiHzV9oBizci8zXonHOJX1ETdYo9inQ==", "hi", "नमस्ते आप कैसे"),
    Marathi(197_595_593, 0, "1ea81e55c4b9b12624c9d02a5b9c1b6f7c871c78a55ff52d333f81cb5136eaf2",
        "MEUCIQC4dlVJ9Ku0zyndTFPjG1r2p68ueitSy4Z3G2elFMPdaQIgP/cIzZ09LdMWA2T2QDhLk+O+eHsjU2tSb5QtzE40rhs=", "mr", "आपण बोलतो");

    val fileName get() = if (language == null) "ggml-${name.lowercase()}.bin" else "indic_conformer_$language.onnx"
    val label get() = when (this) {
        Hindi -> "हिन्दी + Hinglish"
        Marathi -> "मराठी"
        else -> name
    }
    private val engine get() = if (language == null) "1.9.5-dev" else "1.32.0"
    val version get() = "$engine-${name.lowercase()}"
    fun trusted(blocks: ByteArray): Boolean {
        val decoder = Base64.getDecoder()
        val key = if (language != null) "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEQ8nCvkeH53dL7sLDLm+YexTd80KuMnvsL82z/VQSLhFBRj/ku2AUMfDqDM1aPmroHO6UD7gkIUUo4yv5uJRWxw=="
            else "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEf3GDQS9BYamgvy+D1ubCpq3GxNnucCWJrRv8FIqGld070a24ObTAlGqyAwA6/z8FsF5rV3wvm6EEWRGmj3jUHA=="
        return Signature.getInstance("SHA256withECDSA").run {
            initVerify(KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(decoder.decode(key))))
            update("${name.lowercase()}|${language ?: "en,hi,mr"}|$engine|$bytes|$sha|$checkPhrase|".toByteArray())
            update(blocks)
            verify(decoder.decode(signature))
        }
    }
}

/** One Whisper slot and two independent local language slots. Authenticate each block before writing it, even with a non-seekable picker. */
internal class SpeechPack(private val root: File, private val assets: AssetManager,
                          private val selfTest: (File, SpeechModel) -> Boolean) {
    val revision = kotlinx.coroutines.flow.MutableStateFlow(0)
    private val pending = root.resolve("pending")
    private fun active(model: SpeechModel) = root.resolve(model.language ?: "model")
    private val bundled by lazy { assets.list("").orEmpty().toSet() }

    fun included(model: SpeechModel) = when (model) {
        SpeechModel.Tiny -> "tiny.bin" in bundled
        SpeechModel.Base -> false
        else -> model.fileName in bundled
    }

    private fun specialist(language: String) = when (language) {
        "hi", "hi-Latn" -> SpeechModel.Hindi
        "mr" -> SpeechModel.Marathi
        else -> null
    }

    private fun verify(model: SpeechModel, input: InputStream, out: OutputStream? = null): Boolean {
        val blocks = assets.open("speech-${model.name.lowercase()}.blocks").use { it.readBytes() }
        if (!model.trusted(blocks)) return false
        val digest = MessageDigest.getInstance("SHA-256")
        // Verify each block before writing an import. For existing files, the
        // signed whole-file digest suffices and avoids hashing every byte twice.
        val part = out?.let { MessageDigest.getInstance("SHA-256") }
        val bytes = ByteArray(1 shl 20)
        var remaining = model.bytes
        var index = 0
        while (remaining > 0) {
            val length = minOf(bytes.size.toLong(), remaining).toInt()
            var offset = 0
            while (offset < length) {
                checkInterrupted()
                val n = input.read(bytes, offset, length - offset)
                if (n <= 0) return false
                offset += n
            }
            if (part != null) {
                part.update(bytes, 0, length)
                if (!part.digest().contentEquals(blocks.copyOfRange(index, index + 32))) return false
                index += 32
            }
            digest.update(bytes, 0, length)
            out?.write(bytes, 0, length)
            remaining -= length
        }
        return input.read() == -1 && digest.digest().joinToString("") { "%02x".format(it) } == model.sha
    }

    @Synchronized fun current(slot: SpeechModel = SpeechModel.Tiny): SpeechModel? {
        pending.delete()
        if (slot.language != null && included(slot)) return slot
        val file = active(slot)
        val model = SpeechModel.entries.firstOrNull { it.language == slot.language && it.bytes == file.length() }
        return model?.takeIf { file.inputStream().use { verify(model, it) } }
            ?: SpeechModel.Tiny.takeIf { slot.language == null && included(it) }
    }

    // Hold the same lock as install/remove through authentication AND native loading.
    @Synchronized fun openTiny(): FileSpeech.Model {
        require(included(SpeechModel.Tiny) || current() == SpeechModel.Tiny)
        checkInterrupted()
        return FileSpeech.Model(
            if (included(SpeechModel.Tiny)) bundledTiny() else active(SpeechModel.Tiny), SpeechModel.Tiny
        )
    }

    private fun bundledTiny(): File {
        val model = SpeechModel.Tiny
        // Reuse the private cache from earlier OnPhone installs.
        val file = requireNotNull(root.parentFile).resolve("test-tiny.bin")
        if (file.isFile && file.inputStream().use { verify(model, it) }) return file
        val staging = file.resolveSibling("test-tiny.tmp")
        try {
            check(assets.open("tiny.bin").use { source ->
                staging.outputStream().use { verify(model, source, it) }
            }) { "Bundled speech model failed verification" }
            Files.move(staging.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            return file
        } finally {
            staging.delete()
        }
    }

    @Synchronized fun available(language: String): Boolean =
        specialist(language)?.let { current(it) } != null || current() != null

    @Synchronized fun install(model: SpeechModel, input: InputStream): Boolean {
        if (included(model)) return false
        root.mkdirs()
        try {
            pending.outputStream().use {
                if (!verify(model, input, it)) return false
                it.fd.sync()
            }
            checkInterrupted()
            if (!selfTest(pending, model)) return false
            checkInterrupted()
            Files.move(pending.toPath(), active(model).toPath(), StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING)
            revision.value++
            return true
        } finally {
            pending.delete()
        }
    }

    @Synchronized fun remove(slot: SpeechModel): Boolean {
        val file = active(slot)
        val removed = (slot.language == null || !included(slot)) && (!file.exists() || file.delete())
        if (removed) revision.value++
        return removed
    }

    @Synchronized fun remove() = root.deleteRecursively().also { revision.value++ }

    @Synchronized fun read(input: InputStream, language: String, required: SpeechModel? = null): SpeechDraft {
        val preferred = specialist(language)?.let { current(it) }
        val base = if (preferred == null) requireNotNull(current()) else null
        require(required == null || (preferred ?: base) == required)
        checkInterrupted()
        val audio = AudioFile.read(input)
        return try {
            val mixed = language == "hi-Latn"
            val local = if (preferred != null) {
                val file = if (included(preferred)) null else active(preferred)
                IndicReader.read(assets, file, preferred, audio, mixed)
            } else null
            val draft = local ?: run {
                val model = base ?: requireNotNull(current())
                require(required == null || required == model)
                val file = if (model == SpeechModel.Tiny && included(model)) bundledTiny() else active(model)
                FileSpeech.read(file, model, audio, language, assets)
            }
            if (mixed) Hinglish.format(draft) else draft
        } finally {
            audio.data.fill(0)
        }
    }
}

/** Times are centiseconds on the recording clock. Silence and missed speech are indistinguishable. */
internal data class SpeechDraft(
    val spans: List<SpeechSpan>,
    val duration: Int = spans.last().end,
    val partialWords: Boolean = false
) : MediaDraft {
    val incomplete get() = partialWords || gaps.isNotEmpty()
    val gaps = buildMap {
        require(spans.isNotEmpty() && duration in 1..60_000)
        var previous = 0
        for ((index, span) in spans.withIndex()) {
            require(span.start >= previous && span.end in (span.start + 1)..duration)
            if (span.start - previous >= 200) put(index, previous until span.start)
            previous = span.end
        }
        if (duration - previous >= 200) put(spans.size, previous until duration)
    }

    // Do not invent a continuous sentence across a region that was never transcribed.
    fun reviewedText(lines: List<String> = spans.map { it.text }) = buildString {
        require(lines.size == spans.size)
        lines.forEachIndexed { index, line ->
            if (index > 0) append(if (index in gaps) '\n' else ' ')
            append(line)
        }
    }
}

/** Every spelling has already passed through the same privacy mask. */
internal data class SpeechSpan(val start: Int, val end: Int, val text: String,
                               val original: String? = null, val english: String? = null)

/** Reject degenerate decoder loops and text in an unexpected script before user review. */
internal object SpeechQuality {
    private val word = Regex("""[\p{L}\p{M}]+""")
    private val syllableLoop = Regex("""([\p{L}\p{M}]{1,5})\1{4,}""")
    // Very short syllables such as "ka" also occur in decoder noise.
    private val romanHindi = Regex(
        """(?i)\b(?:aap(?:ka|ki|ke)?|apna|apni|main|mujhe|tum|tumhara|hum|mera|meri|hai|hain|hoon|""" +
            """nahi|nahin|mat|kabhi|kisi|kya|kyun|kaise|kahan|abhi|jaldi|turant|aaj|kal|theek|""" +
            """chahiye|hoga|jayega|karo|kijiye|karna|batao|batana|bataiye|bhejo|bolo|paise|khata)\b"""
    )
    private val romanMarathi = Regex(
        """(?i)\b(?:tumhi|tumcha|tumche|tumchi|tumhala|aapan|aaple|aamhi|maza|majha|mala|""" +
            """aahe|ahe|nahi|naka|nako|kadhi|kunala|konala|kase|kiti|kuthe|udya|aaj|""" +
            """ata|aata|lagech|pahije|kara|sanga|sangu|pathva|dya|hoil|khate|paise)\b"""
    )

    fun hasDevanagari(text: String) = text.any { it.isLetter() && it in '\u0900'..'\u097f' }

    private fun roman(text: String, pattern: Regex, minimum: Int): Boolean {
        if (text.any { it.isLetter() && it !in 'a'..'z' && it !in 'A'..'Z' }) return false
        return pattern.findAll(text).map { it.value.lowercase() }.distinct().take(minimum).count() == minimum
    }

    fun readable(text: String, language: String): Boolean {
        val expected = when (language) {
            "en" -> text.any { it in 'a'..'z' || it in 'A'..'Z' }
            "hi" -> hasDevanagari(text) || roman(text, romanHindi, 2)
            "mr" -> hasDevanagari(text) || roman(text, romanMarathi, 2)
            "hi-Latn" -> hasDevanagari(text) || roman(text, romanHindi, 1)
            else -> false
        }
        if (!expected || syllableLoop.containsMatchIn(text)) return false
        var previous = ""
        var repeated = 0
        for (match in word.findAll(text)) {
            val current = match.value.lowercase()
            repeated = if (current == previous) repeated + 1 else 1
            if (repeated >= 6) return false
            previous = current
        }
        return true
    }
}

internal object FileSpeech {
    init { System.loadLibrary("cs_media") }
    private external fun loadModel(file: String, layers: Int): Long
    private external fun releaseModel(handle: Long)
    private external fun recognize(handle: Long, samples: ShortArray, count: Int, language: String,
                                   thread: Thread): ByteArray?

    /** One exclusive reader. Stop never waits for inference or frees a context under JNI. */
    class Model internal constructor(file: File, model: SpeechModel) : AutoCloseable {
        private var handle = loadModel(file.absolutePath, model.layers).also { check(it != 0L) }
        private var reading = false
        private var closed = false

        fun decode(pcm: ShortArray, count: Int, language: String): ByteArray {
            checkInterrupted()
            val current = synchronized(this) {
                check(!reading && !closed)
                reading = true
                handle
            }
            try {
                val result = recognize(current, pcm, count, language, Thread.currentThread())
                if (synchronized(this) { closed } || Thread.currentThread().isInterrupted) {
                    result?.fill(0)
                    checkInterrupted()
                    error("Reader closed")
                }
                return requireNotNull(result)
            } finally {
                synchronized(this) {
                    reading = false
                    if (closed) release()
                }
            }
        }

        @Synchronized override fun close() {
            closed = true
            if (!reading) release()
        }

        private fun release() {
            if (handle != 0L) releaseModel(handle)
            handle = 0
        }
    }

    fun english(model: Model, pcm: ShortArray): SpeechDraft {
        require(pcm.size >= 1600 && pcm.any { kotlin.math.abs(it.toInt()) > 128 })
        return parse(model.decode(pcm, pcm.size, "en"), pcm.size, "en") { error("Unreadable speech") }
    }

    fun selfTest(file: File, model: SpeechModel, assets: AssetManager): Boolean {
        val lang = model.language
        val audio = assets.open("speech-${lang ?: "check"}.wav").use(AudioFile::read)
        return try {
            if (lang == null) read(file, model, audio, "en", assets).reviewedText().contains(model.checkPhrase, true)
            else IndicReader.check(assets, file, model, audio)
        } finally {
            audio.data.fill(0)
        }
    }

    @Synchronized fun read(file: File, model: SpeechModel, samples: Samples, language: String,
                           assets: AssetManager): SpeechDraft {
        val decoder = if (language == "hi-Latn") "hi" else language
        require(decoder == "en" || decoder == "hi" || decoder == "mr")
        checkInterrupted()
        val bytes = Model(file, model).use { it.decode(samples.data, samples.count, decoder) }
        return parse(bytes, samples.count, language) {
            require(decoder != "en")
            // The word spotter alone can never clear a file. Ask the independent
            // network to verify short readings against the original PCM and a shifted grid.
            requireNotNull(IndicWords.read(samples, assets, verify = true))
        }
    }

    private fun parse(bytes: ByteArray, count: Int, language: String, fallback: () -> SpeechDraft): SpeechDraft {
        val output = try {
            checkInterrupted()
            bytes.decodeToString()
        } finally { bytes.fill(0) }
        val duration = count / 160
        val spans = output.lineSequence().filter { it.isNotBlank() }.mapNotNull {
            val (start, end, raw) = it.split('\t', limit = 3)
            val text = raw.trim()
            val from = start.toInt().coerceIn(0, duration)
            val to = end.toInt().coerceIn(from, duration)
            if (text.isBlank() || from == to) null else SpeechSpan(from, to, text)
        }.toList()
        val raw = spans.joinToString("\n") { it.text }
        require(raw.length <= com.example.scamcallmonitor.detection.TextScamChecker.MAX_CHARS)
        // Mask spoken numbers across segment boundaries before displaying any line.
        val text = MediaText.mask(raw)
        if (!SpeechQuality.readable(text, language)) return fallback()
        val lines = text.split('\n')
        require(lines.size == spans.size)
        // A phonetic Latin rendering can lose negation or a loanword.
        // Keep it editable and carry uncertainty into the resulting check.
        val phonetic = language != "en" && !SpeechQuality.hasDevanagari(text)
        return SpeechDraft(spans.mapIndexed { index, span -> span.copy(text = lines[index]) }, duration,
            partialWords = phonetic)
    }
}
