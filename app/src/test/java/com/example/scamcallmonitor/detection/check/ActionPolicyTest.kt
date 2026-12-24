package com.example.scamcallmonitor.detection.check

import org.junit.Assert.*
import org.junit.Test

class ActionPolicyTest {
    @Test fun d08_replayNeverGrantsAnEffectAndEachTapMustBelongToTheActiveSession() {
        for (source in Source.entries) {
            val item = EvidenceReader.read("Account blocked. Give your OTP", "i", source, 0)
            assertEquals(Level.DANGER, Detector.evaluate(listOf(item)).level)
            for (effect in Effect.entries) {
                fun allows(active: String? = "s", tap: Boolean = true, consent: Boolean = true) =
                    ActionPolicy.allows(effect, source, "s", active, tap, consent)
                assertFalse(allows(null))
                assertFalse(allows("previous"))
                assertFalse(allows(tap = false))
                assertFalse(allows(consent = false))
                val expected = source == Source.MANUAL || (effect == Effect.SAVE_SUMMARY &&
                    source in listOf(Source.TEXT, Source.SHARED, Source.QR))
                assertEquals(expected, allows())
            }
        }
    }
}
