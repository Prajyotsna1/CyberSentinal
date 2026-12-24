package com.example.scamcallmonitor.media

import com.example.scamcallmonitor.detection.check.*
import org.junit.Assert.*
import org.junit.Test

/** Development regressions. These phrases must be excluded from independent evaluation. */
class CriticalMeaningTest {
    private fun readings(input: String): List<Evidence> {
        val recording = Ticket("test", 1, Source.RECORDING, 0)
        return listOf(EvidenceReader.read(input, "sample", Source.TEXT, 0),
            MediaText.evidence(recording, MediaText.confirmed(input, Source.RECORDING)))
    }

    @Test fun negatedInstructionsAreNotRequestsEvenWithUrgency() {
        for (line in listOf(
            "OTP kabhi share na karein", "Abhi apna PIN na daalein", "OTP share nakos",
            "अपना ओटीपी अभी शेयर ना करें", "रिफंड के लिए पिन ना डालें", "कभी भी ओटीपी ना बताएं",
            "तुझा ओटीपी लगेच सांगू नकोस", "पिन शेअर करू नयेत", "Do not share your CVV immediately"
        )) for (item in readings(line)) {
            assertTrue(line, item.facts.any { it.kind == Kind.PROTECTIVE })
            assertFalse(line, item.facts.any { it.stage == Stage.DEMAND })
            assertEquals(line, Level.NO_CLEAR_WARNING, Detector.evaluate(listOf(item)).level)
        }
    }

    @Test fun shortPoliteAndMixedRequestsStillRequireIndependentPressure() {
        for (line in listOf(
            "मला तुमचा ओटीपी सांगाल का", "तुमचा पिन कळवाल का", "तुमचा ओटीपी पाठवाल का",
            "तुझा पिन सांग", "तुमचा ओटीपी सांगा", "OTP saanga", "OTP pathava",
            "अपना सी वी वी बताइए", "Share your C V V", "सी व्ही व्ही शेअर करा"
        )) {
            for (item in readings(line)) {
                assertEquals(line, Level.CAUTION, Detector.evaluate(listOf(item)).level)
            }
            for (item in readings("लगेच $line")) {
                assertEquals(line, Level.DANGER, Detector.evaluate(listOf(item)).level)
            }
        }
        for (line in listOf("पैसे लगेच पाठवा", "पैसे अभी भेजिए", "paise abhi bhejo")) {
            for (item in readings(line)) assertEquals(line, Level.DANGER, Detector.evaluate(listOf(item)).level)
        }
    }

    @Test fun protectAgainstOvermatchingAndKeepOriginalCueOffsets() {
        for (line in listOf("आम्ही तुमचा पिन सांगू", "मी माझा पिन सांगितला", "ते तुमचा कोड सांगतील",
            "तुमचा पिन सांगू नये", "OTP सांगणारा कोण होता", "OTP share nahi karna",
            "पैसे लगेच पाठवू नका", "पैसे अभी ना भेजें", "CVV is printed on the card")) {
            for (item in readings(line)) assertFalse(line, item.facts.any { it.stage == Stage.DEMAND })
        }
        val text = "🔒 अपना  सी  वी वी अभी बताइए"
        val fact = readings(text).first().facts.single { it.kind == Kind.GIVE_CODE }
        assertEquals(Cue.CVV, fact.cue)
        assertEquals("सी  वी वी", text.substring(requireNotNull(fact.range)))
    }

    @Test fun aRetryCannotMoveOrReplaceANegativeToImproveConfidence() {
        fun reading(text: String, score: Double) = CtcReading(listOf(SpeechSpan(0, 90, text)), score, false)
        for ((first, retry) in listOf(
            "OTP share nhi karna" to "OTP share bhi karna",
            "पिन शेअर करू नये" to "पिन शेअर करू लगेच",
            "OTP share mat karo अभी" to "OTP share abhi karo मत",
            "OTP share करू नकोस" to "OTP share करू लगेच",
            "don’t share the code" to "please share the code"
        )) {
            val original = reading(first, .79)
            assertSame(first, original, original.prefer(reading(retry, .98)))
        }
    }

    @Test fun mixedSpokenDigitsStayMaskedAcrossPausesAndSpellings() {
        for (line in listOf("one २ three", "zero\n7 सात", "एक don teen", "शून्य दोन\nतीन chaar",
            "eight नऊ\n९", "सहा sat aath", "zero चार ५६")) {
            val masked = MediaText.mask(line)
            assertFalse(line, masked.any { it.isLetterOrDigit() })
            assertEquals(line.lines().size, masked.lines().size)
        }
        assertEquals("do not share your OTP", MediaText.mask("do not share your OTP"))
        assertEquals("Pay •• now", MediaText.mask("Pay 12 now"))
    }
}
