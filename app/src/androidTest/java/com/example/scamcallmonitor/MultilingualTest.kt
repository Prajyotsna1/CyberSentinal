package com.example.scamcallmonitor

import androidx.test.platform.app.InstrumentationRegistry
import com.example.scamcallmonitor.detection.ScamClassifier
import com.example.scamcallmonitor.detection.TextScamChecker
import com.example.scamcallmonitor.detection.TextVerdict
import com.example.scamcallmonitor.detection.check.*
import org.junit.Assert.*
import org.junit.Test

/** Exercise Android's regex and Unicode implementation as well as the host JVM. */
class MultilingualTest {
    @Test fun syntheticContrastsUseTheInstalledModelAndOnlyTestAssets() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val assets = instrumentation.targetContext.assets
        val model = ScamClassifier.fromJson(assets.open("scam_model.json").bufferedReader().use { it.readText() })
        val failures = mutableListOf<String>()
        for (language in listOf("en", "hi", "mr", "hinglish")) {
            val file = "$language.txt"
            assertFalse(assets.list("")!!.contains(file))
            val pairs = instrumentation.context.assets.open(file).bufferedReader().use { it.readLines() }
            assertEquals(50, pairs.size)
            pairs.forEachIndexed { i, pair ->
                val cases = pair.split('|')
                assertEquals(2, cases.size)
                cases.forEachIndexed { index, message ->
                    val item = EvidenceReader.read(message, "case", Source.TEXT, 0) {
                        TextScamChecker.check(it, model).verdict != TextVerdict.SAFE
                    }
                    val level = Detector.evaluate(listOf(item)).level
                    val expected = if (index == 0) Level.DANGER else Level.NO_CLEAR_WARNING
                    if (level != expected) failures += "$language ${i + 1} $index $level ${item.facts.map { it.kind }}"
                }
            }
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }
}
