package com.example.scamcallmonitor.ui

import com.example.scamcallmonitor.detection.check.*
import com.example.scamcallmonitor.state.*
import org.junit.Assert.*
import org.junit.Test

class DemoScriptTest {
    @Test fun b03_d08_allLocalizedDemosUseIndependentCallerEvidence() {
        for (s in listOf(AppStrings.EN, AppStrings.HI, AppStrings.MR, AppStrings.HINGLISH)) {
            val scripts = DemoScripts(s)
            for (scenario in DemoScenario.entries) {
                val lines = scripts.lines(scenario).filter { it.first == Speaker.CALLER }
                val inputs = lines.mapIndexed { i, (_, text) ->
                    EvidenceReader.message(text, "line-$i", Source.PRACTICE, i * 3000L)
                }
                val final = Detector.evaluate(inputs)
                val expected = if (scenario == DemoScenario.ADVICE) Level.NO_CLEAR_WARNING else Level.DANGER
                assertEquals(scripts.title(scenario), expected, final.level)
                assertNotEquals(Level.DANGER, Detector.evaluate(inputs.dropLast(1)).level)
                assertEquals(final.reason, Detector.evaluate(lines.mapIndexed { i, (_, text) ->
                    EvidenceReader.message(text, "line-$i", Source.TEXT, i * 3000L)
                }).reason)
            }
        }
    }
}
