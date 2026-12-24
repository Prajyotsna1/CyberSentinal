package com.example.scamcallmonitor.media

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.*

class NarrowBandTest {
    @Test fun interpolatesOnlyMissingSamplesWithoutReadingPastTheCut() {
        val samples = ShortArray(2000) { i ->
            (16000 * sin(2 * PI * 1200 * (i / 2) / 8000)).roundToInt().toShort()
        }
        val copy = samples.clone()
        val output = NarrowBand.interpolate(samples, 0, samples.size)
        assertArrayEquals(copy, samples)
        for (i in output.indices step 2) assertEquals(samples[i], output[i])
        for (i in 21 until output.size - 20 step 2) {
            assertEquals(16000 * sin(2 * PI * 1200 * i / 16000), output[i].toDouble(), 4.0)
        }
        for (value in listOf(Short.MIN_VALUE, 0.toShort(), Short.MAX_VALUE)) {
            samples.fill(value, 8, 98)
            assertArrayEquals(ShortArray(90) { value }, NarrowBand.interpolate(samples, 8, 90))
        }
        assertThrows(IllegalArgumentException::class.java) { NarrowBand.interpolate(samples, 3, 90) }
        assertThrows(IllegalArgumentException::class.java) { NarrowBand.interpolate(samples, 8, 89) }
    }

    @Test fun retriesCannotRewritePolarityDigitsOrTiming() {
        fun read(text: String, start: Int = 5, score: Double = .96) =
            CtcReading(listOf(SpeechSpan(start, start + 100, text)), score, false)
        val initial = read("पैसे ८० पाठवू नका", 1505, .65)
        for (other in listOf("पैसे ८० पाठवा आता", "पैसे ८० नका पाठवू", "पैसे ९० पाठवू नका",
            "पैसे ८० पाठवू नका नका")) assertSame(initial, initial.acousticRetry(read(other), 1500))
        assertSame(initial, initial.acousticRetry(read("ते पैसे पाठवा"), 0))
        val weak = read("अभी कोड मत बताऔ", 1505, .68)
        val better = weak.acousticRetry(read("अभी कोड मत बताओ", 10), 1500)
        assertEquals(SpeechSpan(1505, 1605, "अभी कोड मत बताओ"), better.spans.single())
        assertTrue(better.unknown)
        val usable = weak.copy(confidence = .70)
        assertSame(usable, usable.acousticRetry(read("अभी कोड मत बताओ"), 1500))
        val gap = read("शब्द समजले नाहीत", 200, .64)
        assertSame(gap, gap.acousticRetry(read("शब्द समजले नाहीत", 195), 0))
    }

    @Test fun aWeakTurnNeedsSharedWordsInOrderAndStaysIncomplete() {
        fun read(text: String, confidence: Double) = CtcReading(listOf(SpeechSpan(12, 270, text)), confidence, false)
        val first = read("अपना कोड किसी को मत बताउ", .62)
        val retry = read("अपना कोड किसी को मत बताओ", .81)
        val partial = first.recoverTurn(retry)
        assertEquals(retry.spans, partial.spans)
        assertTrue(partial.unknown && partial.agreementOnly)
        assertSame(first, first.recoverTurn(retry.copy(confidence = .74)))
        assertSame(first, first.recoverTurn(retry.copy(unknown = true)))
        assertSame(first, first.recoverTurn(read("अपना कोड किसी को अब बताओ", .95)))
        assertSame(first, first.recoverTurn(read("कोड अपना किसी को मत बताओ", .95)))
        assertSame(first, first.recoverTurn(read("यह बिल कल ही जमा करें", .95)))
        val number = read("रक्कम ३० रुपये आता भरावी लागेल", .62)
        assertSame(number, number.recoverTurn(read("रक्कम ३ ० रुपये आता भरावी लागेल", .95)))
    }
}
