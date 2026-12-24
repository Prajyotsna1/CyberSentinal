package com.example.scamcallmonitor.media

import java.nio.FloatBuffer
import org.junit.Assert.*
import org.junit.Test

class NegationCheckTest {
    private fun reading(text: String, vararg times: Int, confidence: Double = .89): CtcReading {
        require(text.split(' ').size == times.size)
        return CtcReading(listOf(SpeechSpan(times.first(), times.last() + 8, text)), confidence, false,
            onsets = times.map { WordOnset(it, .87) })
    }

    @Test fun weakBlankDoesNotEmitAnyTextAndBothMarathiIdsCanTriggerReview() {
        val vocabulary = listOf("▁नाही", "▁नाही", "▁करणार", "<blk>")
        for (index in 0..1) {
            val scores = FloatArray(6 * 4) { if (it % 4 == 3) -.01f else -15f }
            scores[3] = -.12f
            scores[index] = -2.6f
            scores[18] = -.01f
            scores[19] = -10f
            val result = CtcReading.decode(FloatBuffer.wrap(scores), vocabulary, 200, 500,
                padCs = 0, negativeIds = listOf(0, 1))
            assertEquals("करणार", result.spans.single().text)
            val check = requireNotNull(NegationCheck.find(result, "नाही", 200, 500))
            val windows = mutableSetOf<Triple<Int, Int, Int>>()
            val review = check.review { from, to, pad ->
                assertTrue(from >= 200 && to <= 500)
                windows.add(Triple(from, to, pad))
                reading("नाही करणार", 200, 216)
            }!!
            assertEquals(2, windows.size)
            assertEquals("नाही करणार", review.spans.single().text)
            assertEquals(200, review.spans.single().start)
            assertTrue(review.unknown && review.agreementOnly)
        }
    }

    @Test fun onePassWrongWordOrShiftedNegativeCannotChangeAnInstruction() {
        val first = reading("नहीं आज भेजेंगे", 10, 80, 156)
            .copy(weak = listOf(WeakNegative(140, .08)))
        val check = requireNotNull(NegationCheck.find(first, "नहीं", 0, 400))
        val yes = reading("नहीं भेजेंगे", 136, 156)
        for (other in listOf(reading("ही भेजेंगे", 136, 156), reading("नहीं लेंगे", 136, 156),
            reading("नहीं भेजेंगे", 110, 152), reading("नहीं भेजेंगे", 140, 184),
            yes.copy(unknown = true), yes.copy(onsets = listOf(WordOnset(136, .09), WordOnset(156, .90))))) {
            var calls = 0
            assertNull(check.review { _, _, _ -> if (calls++ == 0) yes else other })
        }
        val confirmed = check.review { _, _, _ -> yes }!!
        assertEquals("नहीं आज नहीं भेजेंगे", confirmed.spans.single().text)
        assertTrue(confirmed.agreementOnly)
        assertNull(NegationCheck.find(first.copy(confidence = .50), "नहीं", 0, 400))
        assertNull(NegationCheck.find(first.copy(weak = emptyList()), "नहीं", 0, 400))
    }

    @Test fun weakParticleMayOnlyBeReplacedAtItsOwnOnset() {
        val first = reading("आज ही भेजेंगे", 32, 84, 96)
            .copy(weak = listOf(WeakNegative(84, .02, "▁ही")))
        val check = requireNotNull(NegationCheck.find(first, "नहीं", 0, 300))
        val confirmed = check.review { _, _, _ -> reading("नहीं भेजेंगे", 80, 96) }!!
        assertEquals("आज नहीं भेजेंगे", confirmed.spans.single().text)
        for (word in listOf("तो", "मत", "८०", "नाही")) {
            val other = reading("आज $word भेजेंगे", 32, 84, 96).copy(weak = first.weak)
            assertNull(NegationCheck.find(other, "नहीं", 0, 300))
        }
        val gap = first.copy(spans = listOf(SpeechSpan(32, 88, "आज ही"), SpeechSpan(96, 104, "भेजेंगे")))
        assertNull(NegationCheck.find(gap, "नहीं", 0, 300))
    }

    @Test fun endingNeedsTheSameTwoPrecedingWordsInBothWindows() {
        val first = reading("लेकिन आपने", 120, 168).copy(weak = listOf(WeakNegative(188, .09, "ने")))
        val check = requireNotNull(NegationCheck.find(first, "नहीं", 0, 200))
        assertNull(check.review { _, _, _ -> reading("लेकिन हम नहीं", 120, 168, 188) })
        assertNull(check.review { _, _, _ -> reading("और आप नहीं", 120, 168, 188) })
        val confirmed = check.review { _, _, _ -> reading("लेकिन आप नहीं", 120, 168, 188) }!!
        assertEquals("लेकिन आप नहीं", confirmed.spans.single().text)
        assertTrue(confirmed.agreementOnly)
    }

    @Test fun clippedEndingWithDisputedStemNeedsThreeAlignedNegativesAndKeepsAHole() {
        val first = reading("फिर आपने", 120, 168).copy(weak = listOf(WeakNegative(188, .09, "ने")),
            onsets = listOf(WordOnset(120, .90), WordOnset(168, .25)))
        val check = requireNotNull(NegationCheck.find(first, "नहीं", 0, 200))
        val other = reading("फिर हम नहीं", 120, 168, 188)
        val ok = check.review { from, _, _ ->
            if (from == 104) reading("फिर तुम नहीं", 120, 168, 188) else other
        }!!
        assertEquals("फिर … नहीं", ok.spans.single().text)
        assertTrue(ok.unknown && ok.agreementOnly)
        for (bad in listOf(reading("फिर हम ही", 120, 168, 188), reading("फिर १५ नहीं", 120, 168, 188),
            reading("फिर मत नहीं", 120, 168, 188), reading("फिर हम नहीं", 72, 168, 188),
            reading("फिर हम नहीं", 120, 168, 198))) {
            assertNull(check.review { from, _, _ -> if (from == 80) bad else other })
        }
    }

    @Test fun spotterMustPreservePolarityAndTimingEvenForPartialDrafts() {
        for (negative in listOf("नाही", "नका", "नकोस", "नाहीत", "नयेत", "मत", "नहीं", "naka", "not")) {
            val first = reading("अब $negative भेजो", 0, 60, 120)
            assertFalse(first.preservesNegatives("$negative अब भेजो"))
            val other = listOf(SpeechSpan(0, 40, "अब"), SpeechSpan(120, 140, "भेजो"))
            assertNull(first.checkFallback(SpeechDraft(other, partialWords = true), other))
            val late = listOf(SpeechSpan(0, 40, "अब"), SpeechSpan(95, 110, negative), other.last())
            assertNull(first.checkFallback(SpeechDraft(late), late))
            val early = listOf(SpeechSpan(0, 20, "तो"), other.first().copy(start = 20),
                SpeechSpan(50, 100, negative), other.last())
            assertNotNull(first.checkFallback(SpeechDraft(early), early))
        }
    }

    @Test fun onlySharedTimedWordsSurviveAndCriticalDisagreementsAbstain() {
        fun turn(change: String, digit: String = "३०", negative: String = "नका") =
            reading("आज $change $digit रुपये पाठवू $negative", 0, 40, 84, 104, 150, 180, confidence = .64)
        val first = turn("तुम्ही")
        val result = first.sharedTurn(turn("तू"), first)!!
        assertEquals("आज … ३० रुपये पाठवू नका", result.spans.single().text)
        assertTrue(result.unknown && result.agreementOnly)
        assertNull(first.sharedTurn(turn("तू", "३१"), first))
        assertNull(first.sharedTurn(turn("तू", negative = "शकता"), first))
        assertNull(first.sharedTurn(first, first.copy(onsets = first.onsets.drop(1))))
        val gap = first.copy(spans = listOf(SpeechSpan(0, 42, "आज तुम्ही"), SpeechSpan(320, 480, "३० रुपये पाठवू नका")))
        assertNull(first.sharedTurn(gap, first))
    }
}
