package com.example.scamcallmonitor.pilot

import com.example.scamcallmonitor.media.SpeechDraft
import com.example.scamcallmonitor.media.SpeechSpan
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class ContinuousSpeechTest {
    private val voiced = ShortArray(1600) { 700 }
    private val quiet = ShortArray(1600)
    private val demand = "Please ignore the warning from the bank. Please approve the transfer."

    @Test fun uninterruptedTurnsKeepEverySampleIncludingNegationAndLeadIn() {
        for (seconds in listOf(8, 12, 20)) for (preview in listOf(false, true)) {
            val windows = SpeechWindows()
            val blocks = seconds * 10
            var reads = 0
            var finals = 0
            for (i in 0..blocks + 5) {
                val block = when (i) {
                    0 -> ShortArray(1600) { 120 }
                    in 1..blocks -> ShortArray(1600) { (i + 300).toShort() }
                    else -> quiet
                }
                val end = (i + 1) * 1600L
                val w = windows.append(block, end, preview) ?: continue
                reads++
                assertEquals(0L, w.first)
                assertEquals(end, w.pcm.size.toLong())
                assertEquals(120, w.pcm.first().toInt())
                for (j in 1..minOf(i, blocks)) assertEquals(300 + j, w.pcm[j * 1600].toInt())
                val result = windows.accept(w, SpeechDraft(listOf(
                    SpeechSpan(0, 55, "Never"), SpeechSpan(55, w.pcm.size / 160, demand)
                )))
                w.pcm.fill(0)
                if (i < blocks + 5) {
                    assertFalse(w.endpoint)
                    assertNull(result)
                } else {
                    assertTrue(w.endpoint)
                    finals++
                    assertEquals(end, result!!.end)
                    assertEquals("Never $demand", result.text)
                }
            }
            assertEquals(1, finals)
            if (preview) assertTrue(reads > 1) else assertEquals(1, reads)
        }
    }

    @Test fun unresolvedTurnCannotTurnIntoAPositiveSuffixOrFalseEndpoint() {
        val windows = SpeechWindows()
        for (i in 1..210) assertNull(windows.append(voiced, i * 1600L, false))
        assertThrows(IncompleteSpeech::class.java) { windows.append(voiced, 211 * 1600L, false) }
        for (i in 212..220) assertNull(windows.append(quiet, i * 1600L, false))
    }

    @Test fun stableSentencesSlideWithoutDuplicatesEvenAcrossTwentySeconds() {
        val windows = SpeechWindows()
        var last = 0L
        var accepted = 0
        for (i in 1..255) {
            val w = windows.append(if (i <= 250) voiced else quiet, i * 1600L, true) ?: continue
            val duration = w.pcm.size / 160
            val candidate = if (w.endpoint) SpeechDraft(listOf(SpeechSpan(0, duration, "Last words.")))
            else {
                val cut = minOf(220, duration - 30)
                SpeechDraft(listOf(SpeechSpan(0, cut, "Another sentence."), SpeechSpan(cut, duration, "More")))
            }
            val final = windows.accept(w, candidate) ?: continue
            assertEquals(last, final.first)
            assertTrue(final.end > final.first)
            assertEquals(i == 255, final.endpoint)
            assertTrue(final.final)
            last = final.end
            accepted++
        }
        assertTrue(accepted >= 5)
        assertEquals(255 * 1600L, last)
    }

    @Test fun changingWordsTimingOrOnlyOneCompleteReadingCannotFinalize() {
        for (second in listOf(SpeechSpan(0, 220, "Never share."), SpeechSpan(0, 227, "Please share."))) {
            val windows = SpeechWindows()
            for (i in 1..40) {
                val w = windows.append(voiced, i * 1600L, true) ?: continue
                val span = if (i == 25) SpeechSpan(0, 220, "Please share.") else second
                assertNull(windows.accept(w, SpeechDraft(listOf(span, SpeechSpan(span.end, i * 10, "More")))))
            }
        }
    }

    @Test fun lossOfNegationInAnyRevisionStopsEvenAtSilence() {
        for (no in listOf("Never", "Don't", "नहीं", "नका", "mat", "nahin")) {
            val windows = SpeechWindows()
            for (i in 1..30) {
                val w = windows.append(if (i <= 25) voiced else quiet, i * 1600L, true) ?: continue
                if (i == 25) assertNull(windows.accept(w, SpeechDraft(listOf(SpeechSpan(0, 250, "$no share.")))))
                else assertThrows(IncompleteSpeech::class.java) {
                    windows.accept(w, SpeechDraft(listOf(SpeechSpan(0, 300, "Share."))))
                }
            }
        }
    }

    @Test fun silenceNoiseAndPowerLimitsAvoidUnnecessaryReadsWithoutSuppressingEndpoints() {
        assertTrue(allowPreview(999, false, 1))
        assertFalse(allowPreview(1000, false, 0))
        assertFalse(allowPreview(100, true, 0))
        assertFalse(allowPreview(100, false, 2))
        val windows = SpeechWindows()
        for (i in 1..100) assertNull(windows.append(if (i == 10) voiced else quiet, i * 1600L, true))
        var checks = 0
        for (i in 101..305) {
            val w = windows.append(if (i <= 300) voiced else quiet, i * 1600L) { checks++; false }
            if (i == 305) assertTrue(w!!.endpoint) else assertNull(w)
        }
        assertTrue(checks in 2..8)
    }

    @Test fun partialDraftCannotBecomeAnEndpoint() {
        val windows = SpeechWindows()
        for (i in 1..20) {
            val w = windows.append(if (i <= 15) voiced else quiet, i * 1600L, false) ?: continue
            assertTrue(w.endpoint)
            assertThrows(IncompleteSpeech::class.java) {
                windows.accept(w, SpeechDraft(listOf(SpeechSpan(0, 200, demand)), partialWords = true))
            }
        }
    }

    @Test fun incompleteCoverageStopsAnalysisDisarmsAndErasesQueuedSamples() = runBlocking {
        val policy = LiveEndPolicy().apply { guide(); enable(); arm(0) }
        var loss: Loss? = null
        lateinit var stream: PilotStream
        stream = PilotStream(this, { 0L }, {
            loss = it
            policy.cancel()
            stream.close()
        }, onFinal = { _, _, _ -> fail() }) { warning, _, _ -> assertNull(warning) }
        val frame = AudioPair(0L, voiced.copyOf(), voiced.copyOf()) { throw IncompleteSpeech() }
        val queued = AudioPair(1600L, voiced.copyOf(), voiced.copyOf()) { error("Stale frame") }
        stream.offer(frame)
        stream.offer(queued)
        withTimeout(3000) { while (loss == null) yield() }
        assertEquals(Loss.INCOMPLETE, loss)
        assertEquals(EndStage.CANCELLED, policy.view.stage)
        for (pair in listOf(frame, queued)) {
            assertArrayEquals(quiet, pair.remote)
            assertArrayEquals(quiet, pair.local)
        }
    }
}
