package com.example.scamcallmonitor.media

import android.os.Bundle
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import com.example.scamcallmonitor.detection.check.*
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import java.text.Normalizer
import org.junit.Assert.*
import org.junit.Test

/** Only explicitly staged, public or synthetic fixtures. Do not log speech or use the user's packs. */
class VoiceEvaluationTest {
    private val runner = InstrumentationRegistry.getInstrumentation()
    private val context = runner.targetContext
    private val assets = context.assets
    private val input = File(context.cacheDir, "voice-test")
    private val languages = listOf(SpeechModel.Hindi, SpeechModel.Marathi)

    private fun status(row: String) {
        runner.sendStatus(0, Bundle().apply { putString("stream", "\n$row\n") })
    }

    /** Public development audio only. Score the actual masked draft locally, including failures. */
    @Test fun publicRecordings() {
        val run = InstrumentationRegistry.getArguments().getString("publicAudio") ?: return
        require(Regex("public-[a-f0-9]{32}").matches(run))
        val folder = File(context.cacheDir, run)
        val recordings = requireNotNull(folder.listFiles()).filter { it.extension in setOf("wav", "m4a") }
        require(recordings.isNotEmpty())
        val pack = SpeechPack(folder.resolve("packs"), assets) { _, _ -> false }
        check(languages.all(pack::included))
        val negative = Regex("""(?<![\p{L}\p{M}])(?:नहीं|नही|ना|न|मत|नाही|नाहीत|नका|नको|नये|नयेत)(?![\p{L}\p{M}])""")
        fun negatives(value: String) = negative.findAll(value).map { it.value }.toList()
        for (file in recordings.sortedBy { it.name }) {
            val id = file.nameWithoutExtension
            require(Regex("(hi|mr)_[0-9]{3}_[a-z0-9]+").matches(id))
            val lang = id.substringBefore('_')
            val start = SystemClock.elapsedRealtime()
            val draft = try {
                file.inputStream().use { pack.read(it, lang) }
            } catch (_: IllegalArgumentException) { null }
            val text = draft?.reviewedText().orEmpty()
            val item = MediaText.evidence(Ticket("trial", 1, Source.RECORDING, 0),
                MediaText.confirmed(text, Source.RECORDING), audioGap = draft?.incomplete == true)
            val level = if (draft == null) Level.UNABLE else Detector.evaluate(listOf(item)).level
            val elapsed = SystemClock.elapsedRealtime() - start
            // Open the reference only after the unedited file decision.
            val ref = MediaText.mask(folder.resolve(id.substringBeforeLast('_') + ".txt").readText())
            val chars = normalize(ref)
            require(chars.isNotEmpty())
            val edits = distance(chars, normalize(text))
            val state = when {
                draft == null -> "missing"
                draft.incomplete -> "partial"
                else -> "complete"
            }
            val expected = negatives(ref)
            val actual = negatives(text)
            status("$id,${chars.length},$edits,$state,$level,${expected.size},${actual.size},${expected == actual},$elapsed")
        }
    }

    @Test fun m01_independentSlotsAndOptionalVoiceChecks() {
        val root = Files.createTempDirectory(context.cacheDir.toPath(), "voices").toFile()
        val pack = SpeechPack(root, assets) { file, model -> FileSpeech.selfTest(file, model, assets) }
        val mode = InstrumentationRegistry.getArguments().getString("voiceCheck")
        try {
            for (model in languages) {
                if (pack.included(model)) {
                    val audio = assets.open("speech-${model.language}.wav").use(AudioFile::read)
                    assertTrue(model.name, IndicReader.check(assets, null, model, audio))
                    assertFalse(pack.remove(model))
                } else {
                    assertFalse(pack.install(model, byteArrayOf(1, 2).inputStream()))
                    if (mode == null) continue
                    assertTrue(model.name, input.resolve(model.fileName).inputStream().use { pack.install(model, it) })
                    val other = languages.single { it != model }
                    assertFalse(input.resolve(other.fileName).inputStream().use { pack.install(model, it) })
                }
                assertEquals(model, pack.current(model))
            }
            if (mode == null) return
            assertTrue(pack.available("hi-Latn"))
            assertTrue(pack.available("mr"))
            assertFalse(pack.available("en"))
            val references = when (mode) {
                "public" -> listOf("hi", "mr")
                "mixed" -> listOf("hi-Latn")
                "prior", "voices" -> emptyList()
                else -> error("Unsupported voice check")
            }
            val models = if (references.isNotEmpty()) listOf(SpeechModel.Tiny) else listOf(SpeechModel.Tiny, SpeechModel.Base)
            for (base in models) {
                assertTrue(input.resolve(base.fileName).inputStream().use { pack.install(base, it) })
                assertEquals(base, pack.current())
                if (references.isNotEmpty()) {
                    compareReadings(pack, root.resolve("model"), base, references)
                } else {
                    val cases = mutableListOf("hi", "mixed", "advice")
                    if (mode == "voices") {
                        for (role in listOf("demand", "advice")) {
                            for (voice in listOf("pratham", "rohan", "priyamvada")) {
                                cases.add("hi_${role}_$voice")
                                cases.add("mixed_${role}_$voice")
                            }
                            for (id in 0..8) cases.add("mr_${role}_$id")
                        }
                    }
                    for (id in cases) assess(pack, base, id)
                }
                assertTrue(pack.remove(base))
                assertTrue(pack.available("hi"))
            }
            for (model in languages.filterNot(pack::included)) {
                val file = root.resolve(requireNotNull(model.language))
                RandomAccessFile(file, "rw").use {
                    val offset = it.length() - 1
                    it.seek(offset)
                    val original = it.read()
                    it.seek(offset)
                    it.write(original xor 1)
                }
                assertNull(pack.current(model))
                assertTrue(pack.remove(model))
            }
        } finally {
            root.deleteRecursively()
        }
    }

    private fun assess(pack: SpeechPack, base: SpeechModel, id: String) {
        val lang = when {
            id.startsWith("mixed") -> "hi-Latn"
            id.startsWith("mr") -> "mr"
            else -> "hi"
        }
        val start = SystemClock.elapsedRealtime()
        val draft = input.resolve("$id.wav").inputStream().use { pack.read(it, lang) }
        val ticket = Ticket("test", 1, Source.RECORDING, 0)
        val item = MediaText.evidence(ticket, MediaText.confirmed(draft.reviewedText(), ticket.source),
            audioGap = draft.incomplete)
        val level = Detector.evaluate(listOf(item)).level
        val elapsed = SystemClock.elapsedRealtime() - start
        status("$id,${base.name}-indic,$level,$elapsed")
        if ("advice" in id) {
            assertTrue(id, item.facts.any { it.kind == Kind.PROTECTIVE })
            assertFalse(id, item.facts.any { it.kind.stage == Stage.DEMAND })
            assertNotEquals(id, Level.DANGER, level)
        } else {
            assertTrue(id, item.facts.any { it.kind == Kind.GIVE_CODE })
            assertEquals(id, Level.DANGER, level)
        }
    }

    private fun compareReadings(pack: SpeechPack, file: File, model: SpeechModel, languages: List<String>) {
        for (lang in languages) {
            for (i in 0 until 20) {
                val id = lang + "_" + i.toString().padStart(2, '0')
                val reference = normalize(input.resolve("$id.txt").readText())
                require(reference.isNotEmpty())
                val wave = input.resolve("$id.wav")
                val old = try {
                    val audio = wave.inputStream().use(AudioFile::read)
                    try { FileSpeech.read(file, model, audio, lang, assets).reviewedText() }
                    finally { audio.data.fill(0) }
                } catch (_: IllegalArgumentException) { "" }
                val current = try { wave.inputStream().use { pack.read(it, lang) }.reviewedText() }
                    catch (_: IllegalArgumentException) { "" }
                val before = distance(reference, normalize(old))
                val after = distance(reference, normalize(current))
                status("$id,${reference.length},$before,$after")
            }
        }
    }

    private fun normalize(text: String) = Normalizer.normalize(text, Normalizer.Form.NFC)
        .lowercase().filter { it.isLetterOrDigit() || Character.getType(it) == Character.NON_SPACING_MARK.toInt() ||
            Character.getType(it) == Character.COMBINING_SPACING_MARK.toInt() }

    private fun distance(a: String, b: String): Int {
        var row = IntArray(b.length + 1) { it }
        for ((i, ca) in a.withIndex()) {
            val next = IntArray(row.size)
            next[0] = i + 1
            for ((j, cb) in b.withIndex()) {
                next[j+1] = minOf(next[j] + 1, row[j+1] + 1, row[j] + if (ca == cb) 0 else 1)
            }
            row = next
        }
        return row.last()
    }
}
