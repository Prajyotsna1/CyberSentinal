package com.example.scamcallmonitor.media

import android.os.Bundle
import androidx.test.platform.app.InstrumentationRegistry
import com.example.scamcallmonitor.detection.check.*
import java.io.File
import java.nio.file.Files
import java.text.Normalizer
import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Test

/** Compare two installed APKs with the same public clips and no imported fallback packs. */
class HinglishEvaluationTest {
    private fun normalized(text: String) = Normalizer.normalize(text, Normalizer.Form.NFC).lowercase()
    private fun letters(text: String) = normalized(text).filter { it.isLetterOrDigit() ||
        it.category == CharCategory.NON_SPACING_MARK || it.category == CharCategory.COMBINING_SPACING_MARK }
    private val english = Regex("[a-z]+")
    private fun terms(text: String) = english.findAll(normalized(text)).map { it.value }.toList()

    // Word edit distance over an ordered lattice. Every alternative at each
    // position starts with the same row, including multi-word alternatives.
    private fun edits(lattice: List<List<List<String>>>, hypothesis: List<String>): Int {
        var row = IntArray(hypothesis.size + 1) { it }
        for (alternatives in lattice) {
            val best = IntArray(row.size) { Int.MAX_VALUE }
            for (path in alternatives) {
                var costs = row
                for (word in path) {
                    val next = IntArray(row.size)
                    next[0] = costs[0] + 1
                    for ((j, token) in hypothesis.withIndex()) {
                        next[j+1] = minOf(next[j]+1, costs[j+1]+1, costs[j] + if (word == token) 0 else 1)
                    }
                    costs = next
                }
                for (j in best.indices) best[j] = minOf(best[j], costs[j])
            }
            row = best
        }
        return row.last()
    }

    private fun matchingTerms(reference: List<String>, actual: List<String>): Int {
        val row = IntArray(actual.size + 1)
        for (word in reference) {
            var previous = 0
            for ((j, token) in actual.withIndex()) {
                val saved = row[j+1]
                row[j+1] = if (word == token) previous + 1 else maxOf(row[j], saved)
                previous = saved
            }
        }
        return row.last()
    }

    private fun words(text: String) = text.split(Regex("""\s+""")).map(::letters).filter(String::isNotEmpty)

    @Test fun scoringAcceptsAlternateScriptsAndCountsEachTermOnce() {
        val choices = listOf(listOf(words("वेबसाइट"), words("website"), words("web site")), listOf(words("पर")))
        assertEquals(0, edits(choices, words("web site पर")))
        assertEquals(1, edits(choices, words("वेबसाइट")))
        assertEquals(1, edits(choices, words("website की")))
        assertEquals(2, matchingTerms(terms("API API server"), terms("api सर्वर server")))
        assertEquals(1, matchingTerms(terms("API server"), terms("server API")))
    }

    @Test fun optionalOfflineComparisons() {
        val mode = InstrumentationRegistry.getArguments().getString("compareHinglish") ?: return
        require(mode in setOf("technical", "lekha", "compare"))
        val runner = InstrumentationRegistry.getInstrumentation()
        val app = runner.targetContext
        val input = File(app.cacheDir, "mixed-test")
        val root = Files.createTempDirectory(app.cacheDir.toPath(), "compare").toFile()
        val pack = SpeechPack(root, app.assets) { _, _ -> false }
        try {
            assertTrue(pack.included(SpeechModel.Hindi))
            assertNull(pack.current())
            if (mode != "compare") {
                val voices = if (mode == "lekha") 3..3 else 0..3
                for (voice in voices) {
                    for (role in listOf("request", "protect", "work")) {
                        val id = role + "_" + voice
                        val draft = input.resolve("$id.wav").inputStream().use { pack.read(it, "hi-Latn") }
                        val text = draft.reviewedText()
                        val item = MediaText.evidence(Ticket("test", 1, Source.RECORDING, 0),
                            MediaText.confirmed(text, Source.RECORDING), audioGap = draft.incomplete)
                        val decision = Detector.evaluate(listOf(item)).level
                        val expected = if (role == "work") listOf("API", "file", "server", "upload")
                            else listOf("OTP", "share")
                        val found = matchingTerms(expected.map { it.lowercase() }, terms(text))
                        runner.sendStatus(0, Bundle().apply {
                            putString("stream", "\n$id,$decision,$found," + expected.size + "\n")
                        })
                        if (role == "request") assertEquals(id, Level.DANGER, decision)
                        else assertFalse(id, item.facts.any { it.kind.stage == Stage.DEMAND })
                        if (role == "protect") {
                            assertTrue(id, item.facts.any { it.kind == Kind.PROTECTIVE })
                            assertFalse(id, draft.incomplete)
                            assertEquals(id, Level.NO_CLEAR_WARNING, decision)
                        }
                        assertEquals(id, expected.size, found)
                    }
                }
                return
            }
            for ((group, count) in listOf("dev" to 20, "fresh" to 20, "regional" to 42)) {
                for (index in 0 until count) {
                    val id = group + "_" + index.toString().padStart(2, '0')
                    val ref = input.resolve("$id.txt").readText()
                    val transcript = try {
                        input.resolve("$id.wav").inputStream().use { pack.read(it, "hi-Latn") }.reviewedText()
                    } catch (_: IllegalArgumentException) { "" }
                    val stats = if (group == "regional") {
                        val data = JSONArray(ref)
                        val paths = List(data.length()) { i ->
                            val choices = data.getJSONArray(i)
                            List(choices.length()) { j -> words(choices.getString(j)) }.also { require(it.isNotEmpty()) }
                        }
                        listOf(paths.size, edits(paths, words(transcript)), 0, 0)
                    } else {
                        val chars = letters(ref).map { listOf(listOf(it.toString())) }
                        val target = terms(ref)
                        listOf(chars.size, edits(chars, letters(transcript).map(Char::toString)),
                            target.size, matchingTerms(target, terms(transcript)))
                    }
                    val row = (listOf(id) + stats + if (transcript.isBlank()) 1 else 0).joinToString(",")
                    runner.sendStatus(0, Bundle().apply { putString("stream", "\n$row\n") })
                }
            }
        } finally { root.deleteRecursively() }
    }
}
