package com.example.scamcallmonitor.ui

import com.example.scamcallmonitor.detection.check.*
import com.example.scamcallmonitor.ui.practice.*
import org.junit.Assert.*
import org.junit.Test

class PracticeTest {
    @Test fun h01_allPairsUseHomeDecisionsWithNoPermittedSideEffects() {
        val seen = mutableSetOf<String>()
        for (s in listOf(AppStrings.EN, AppStrings.HI, AppStrings.MR, AppStrings.HINGLISH)) {
            assertEquals(Topic.entries, s.practicePairs.map { it.topic })
            for (pair in s.practicePairs) {
                for (example in listOf(pair.demand, pair.ordinary)) {
                    val input = example.message
                    assertTrue(input, seen.add(input))
                    assertTrue(example.explanation.isNotBlank())
                    val decision = example.assess()
                    val home = EvidenceReader.message(input, "example", Source.TEXT, 0)
                    assertEquals(input, Detector.evaluate(listOf(home)), decision)
                    if (example == pair.demand) {
                        assertEquals(input, Level.DANGER, decision.level)
                        assertEquals(input, if (pair.topic == Topic.UPI) Reason.PIN_FOR_RECEIPT else Reason.COERCION,
                            decision.reason)
                    } else {
                        assertEquals(input, Level.NO_CLEAR_WARNING, decision.level)
                    }
                }
            }
        }
        assertEquals(48, seen.size)
        for (effect in Effect.entries) {
            assertFalse(ActionPolicy.allows(effect, Source.PRACTICE, "same", "same", true, true))
        }
    }
}
