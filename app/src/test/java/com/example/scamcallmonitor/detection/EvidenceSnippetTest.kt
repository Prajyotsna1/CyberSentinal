package com.example.scamcallmonitor.detection

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EvidenceSnippetTest {

    // The real transcript of the 2026-12-01 job-scam test call (Whisper Tiny output).
    private val jobCall = listOf(
        "Hi, we are hiring for a part-time welcome.",
        "Home job. You only have to like YouTube video.",
        "and you get 50 rupees per leg.",
        "Join our pedicram group.",
        "For the next task, you need to deploy the 2000s.",
        "the piece first.",
        "Mm-hmm."
    )

    @Test
    fun fillerLastLine_isNotTheSnippet() {
        val s = EvidenceSnippet.build(jobCall, classifier = null)
        assertFalse("snippet should not be filler: $s", s == "Mm-hmm.")
        assertFalse(s.contains("Mm-hmm"))
    }

    @Test
    fun keepsCallOrder_andAtMostThreeLines() {
        val s = EvidenceSnippet.build(
            listOf("Hello sir how are you", "Your KYC has expired, tell me the OTP now", "ok bye", "Your account will be blocked today"),
            classifier = null
        )
        assertTrue(s, s.indexOf("KYC") < s.indexOf("blocked"))
        assertTrue(s.split(" … ").size <= 3)
    }

    @Test
    fun onlyFiller_fallsBackToLastLine() {
        assertEquals("Mm-hmm.", EvidenceSnippet.build(listOf("ok", "Mm-hmm."), classifier = null))
        assertEquals("", EvidenceSnippet.build(emptyList(), classifier = null))
    }
}
