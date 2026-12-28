package com.example.scamcallmonitor.ui

import com.example.scamcallmonitor.detection.check.*
import com.example.scamcallmonitor.ui.practice.*
import org.junit.Assert.*
import org.junit.Test

class PracticeTest {
    @Test fun missedDemandsPrioritizeTheMostDifficultTopicUntilReviewed() {
        var progress = PracticeProgress()
        assertNull(progress.suggested)
        progress = progress.finish(Topic.FAMILY, false).finish(Topic.TASKS, true)
        assertEquals(Topic.TASKS, progress.suggested)
        progress = progress.finish(Topic.LOAN, true).finish(Topic.LOAN, true)
        assertEquals(Topic.LOAN, progress.suggested)
        progress = progress.finish(Topic.LOAN, false)
        assertEquals(Topic.TASKS, progress.suggested)
        progress = progress.finish(Topic.TASKS, false)
        assertNull(progress.suggested)
        assertEquals(3, progress.completed.size)
    }

    @Test fun h01_allPairsUseHomeDecisionsWithNoPermittedSideEffects() {
        val seen = mutableSetOf<String>()
        for (s in listOf(AppStrings.EN, AppStrings.HI, AppStrings.MR, AppStrings.HINGLISH)) {
            assertEquals(Topic.entries, s.practicePairs.map { it.topic })
            for (pair in s.practicePairs.flatMap { listOf(it, s.followUp(it)) }) {
                for (example in listOf(pair.demand, pair.ordinary)) {
                    val input = example.message
                    assertTrue(input, seen.add(input))
                    assertTrue(example.explanation.isNotBlank())
                    val decision = example.assess()
                    val home = EvidenceReader.message(input, "example", Source.TEXT, 0)
                    assertEquals(input, Detector.evaluate(listOf(home)), decision)
                    if (example == pair.demand) {
                        assertEquals(input, Level.DANGER, decision.level)
                        val reason = when (pair.topic) {
                            Topic.UPI -> Reason.PIN_FOR_RECEIPT
                            Topic.TASKS, Topic.LOAN -> Reason.ADVANCE_PAYMENT
                            else -> Reason.COERCION
                        }
                        assertEquals(input, reason, decision.reason)
                    } else {
                        assertEquals(input, Level.NO_CLEAR_WARNING, decision.level)
                    }
                }
            }
        }
        assertEquals(128, seen.size)
        for (effect in Effect.entries) {
            assertFalse(ActionPolicy.allows(effect, Source.PRACTICE, "same", "same", true, true))
        }
    }
}
