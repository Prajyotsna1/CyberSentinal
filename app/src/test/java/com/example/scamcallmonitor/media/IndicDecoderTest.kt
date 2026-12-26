package com.example.scamcallmonitor.media

import java.nio.FloatBuffer
import org.junit.Assert.*
import org.junit.Test

class IndicDecoderTest {
    @Test fun disableAccelerationOnlyOnAndroid15Emulators() {
        for (hardware in listOf("ranchu", "goldfish")) {
            assertFalse(disableKleidiAI(34, hardware))
            assertTrue(disableKleidiAI(35, hardware))
            assertFalse(disableKleidiAI(36, hardware))
        }
        assertFalse(disableKleidiAI(35, "qcom"))
        assertFalse(disableKleidiAI(35, "unknown"))
    }

    private val tokens = listOf("<unk>", "▁अपना", "▁पास", "वर्ड", "▁मत", "▁बताओ", "<blk>")
    private val blank = tokens.lastIndex
    private fun scores(ids: List<Int>): FloatBuffer {
        val buffer = FloatBuffer.allocate(ids.size * tokens.size)
        for (id in ids) tokens.indices.forEach { buffer.put(if (id == it) -0.03f else -12f) }
        buffer.rewind()
        return buffer
    }

    @Test fun collapseRepeatedTokensButKeepSpokenNegationAndWordsAfterBlanks() {
        val result = CtcReading.decode(scores(listOf(blank, 1, 1, 2, 2, 3, 3, 4, blank, 4, 5)), tokens, 0, 180)
        assertEquals("अपना पासवर्ड मत मत बताओ", result.spans.single().text)
        assertTrue(result.confidence in .96..1.0)
        assertFalse(result.unknown)
    }

    @Test fun chunkOffsetPaddingSilenceAndUnknownWordsCannotCreateExtraSpeech() {
        val ids = listOf(0, 1, 2, 3) + List(65) { blank } + listOf(4, 5)
        val result = CtcReading.decode(scores(ids), tokens, 1500, 1760)
        assertEquals(1500, result.spans.first().start)
        assertEquals(1760, result.spans.last().end)
        assertTrue(result.unknown)
        val draft = SpeechDraft(result.spans)
        assertEquals("अपना पासवर्ड\nमत बताओ", draft.reviewedText())
        assertTrue(draft.incomplete)
        val silence = CtcReading.decode(scores(listOf(0, blank, blank)), tokens, 300, 350)
        assertTrue(silence.spans.isEmpty())
        assertEquals(0.0, silence.confidence, 0.0)
    }

    @Test fun rejectBrokenModelOutput() {
        assertThrows(IllegalArgumentException::class.java) {
            CtcReading.decode(FloatBuffer.allocate(tokens.size + 1), tokens, 0, 80)
        }
        assertThrows(IllegalArgumentException::class.java) {
            CtcReading.decode(FloatBuffer.wrap(FloatArray(tokens.size) { Float.NaN }), tokens, 0, 80)
        }
    }
}
