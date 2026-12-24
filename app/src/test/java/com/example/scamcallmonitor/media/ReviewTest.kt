package com.example.scamcallmonitor.media

import com.example.scamcallmonitor.detection.check.*
import com.example.scamcallmonitor.history.CheckSummary
import org.junit.Assert.*
import org.junit.Test

class ReviewTest {
    @Test fun m02_mixedLanguageRequiresRecognizableSpeechAndRejectsSyllableLoops() {
        assertTrue(SpeechQuality.readable("Aapka account block ho jayega", "hi-Latn"))
        assertTrue(SpeechQuality.readable("अपना PIN share मत करो", "hi-Latn"))
        assertTrue(SpeechQuality.readable("Apna password kisi ko mat batao", "hi"))
        assertTrue(SpeechQuality.readable("Tumcha password sangu naka", "mr"))
        assertFalse(SpeechQuality.readable("ka ka abhi abhi dae", "hi"))
        assertFalse(SpeechQuality.readable("ka ka abhi abhi داده", "hi-Latn"))
        assertFalse(SpeechQuality.readable("ka ka ṭhokhho dae ka", "hi-Latn"))
        assertFalse(SpeechQuality.readable("पापा पापापापापापाप", "hi"))
        assertFalse(SpeechQuality.readable("आपाश्वावावावावावावावावावा", "hi-Latn"))
        assertFalse(SpeechQuality.readable("hello", "unknown"))
    }

    @Test fun m02_partialWordsNeedSustainedConfidenceAndCoverage() {
        val vocabulary = listOf("<other>", "आज", "दुकान", "बंद", "है")
        fun frames(id: Int, score: Int, n: Int) = IntArray(n * 2) { if (it % 2 == 0) id else score }
        val speech = frames(1, 970, 12) + frames(2, 980, 10) + frames(3, 990, 10) + frames(4, 960, 9)
        assertNull(WordSequence.decode(speech + frames(0, 980, 40), vocabulary, 200))
        assertNull(WordSequence.decode(frames(2, 990, 35), vocabulary, 100))
        assertNull(WordSequence.decode(speech + frames(3, 870, 70), vocabulary, 230))
        val partial = requireNotNull(WordSequence.decode(speech, vocabulary, 100))
        assertTrue(partial.incomplete)
        assertTrue(partial.gaps.isEmpty())
        assertEquals("आज दुकान बंद है", partial.reviewedText())
    }

    @Test fun indicRetriesMustPreserveEveryWordAndTheOriginalClock() {
        val words = "तुमचा पासवर्ड कुणालाही सांगू नका"
        fun pass(text: String, score: Double, start: Int = 4) =
            CtcReading(listOf(SpeechSpan(start, 200, text)), score, false)
        val first = pass(words, .77)
        val good = pass(words, .89, 12)
        val confirmed = first.verifiedReading(good, good)!!
        assertEquals(first.spans, confirmed.spans)
        assertNull(first.verifiedReading(good, pass(words, .84)))
        assertNull(first.verifiedReading(good, pass(words, .95, 50)))
        assertNull(first.verifiedReading(good, good.copy(unknown = true)))
        assertNull(first.verifiedReading(good, pass(words.removeSuffix(" नका"), .96)))
        assertFalse(first.preservesNegatives("तुमचा पासवर्ड सांगा"))
        assertTrue(pass("ना पिन कभी मत बताओ", .51).preservesNegatives("अपना पिन कभी मत बताओ"))
        assertFalse(pass("ना पिन बताओ", .51).preservesNegatives("अपना पिन बताओ"))
        assertFalse(pass("ना पिन कभी मत बताओ", .81).preservesNegatives("अपना पिन कभी मत बताओ"))
        assertFalse(pass("अपना पिन मत बताओ", .63).preservesNegatives("अपना पिन बताओ"))
    }

    @Test fun wordAgreementRejectsReorderingMissingNegativesAndUncoveredSound() {
        val vocabulary = listOf("<other>", "अपना", "पासवर्ड", "कभी", "मत", "बताओ", "किसी")
        fun reading(vararg ids: Int) = WordSequence.match(IntArray(ids.size * 20) {
            if (it % 2 == 0) ids[it / 20] else 980
        }, vocabulary)!!
        val expected = reading(1, 2, 3, 4, 5)
        val sound = ShortArray(16_000) { 800 }
        fun verify(a: WordSequence, b: WordSequence, c: WordSequence, pcm: ShortArray = sound) =
            a.confirm(b, c, vocabulary, pcm, pcm.size)
        assertFalse(verify(expected, expected, expected)!!.incomplete)
        assertNull(verify(expected, reading(1, 2, 3, 5), expected))
        assertNull(verify(expected, expected, reading(1, 2, 4, 3, 5)))
        assertNull(verify(expected, reading(1, 2, 3, 6, 5), expected))
        assertNull(verify(expected, expected, expected, ShortArray(16_000)))
        val silentWord = sound.copyOf().apply { fill(0, 9600, 12800) }
        assertNull(verify(expected, expected, expected, silentWord))
        val phases = listOf(80 to expected, 160 to expected, 240 to expected)
        assertNotNull(expected.narrowReading(expected, phases, vocabulary, sound, sound.size))
        val disagreement = listOf(80 to reading(1, 2, 3, 6, 5)) + phases.drop(1)
        assertNull(expected.narrowReading(expected, disagreement, vocabulary, sound, sound.size))
        assertNull(expected.narrowReading(expected, phases.take(2), vocabulary, sound, sound.size))
        val gap = reading(1, 2, 0, 3, 4, 5)
        val extra = ShortArray(19_200) { 800 }
        assertNull(verify(gap, gap, gap, extra))
        extra.fill(0, 6400, 9600)
        assertFalse(verify(gap, gap, gap, extra)!!.incomplete)
    }

    @Test fun m02_unreadableSpeechMustUseManualFallback() {
        assertFalse(SpeechQuality.readable("ka ka ka ka ka ka ka", "en"))
        assertFalse(SpeechQuality.readable("का का का का का का", "hi"))
        assertFalse(SpeechQuality.readable("ka da man", "mr"))
        assertFalse(SpeechQuality.readable("••••••", "en"))
        assertTrue(SpeechQuality.readable("तुमचा पासवर्ड सांगा", "mr"))
        assertTrue(SpeechQuality.readable("Never share your password.", "en"))
    }

    @Test fun m03_reportedAmountIsNeverAPaymentOrExportable() {
        assertEquals("2000.50", ScreenshotAmount.find("Send INR 2,000.50 now"))
        assertEquals("123", ScreenshotAmount.find("Pay ₹123 today"))
        for (value in listOf("OTP 12345", "₹123456", "INR 12,34", "₹123 and Rs 800", "₹0", "₹5.999"))
            assertNull(value, ScreenshotAmount.find(value))
        val session = CheckSession { 0L }
        val ticket = requireNotNull(session.begin(Source.OCR))
        val item = MediaText.evidence(ticket, MediaText.confirmed("Send money immediately."),
            ScreenshotAmount.paise("1250.25"))
        session.finish(ticket, item)
        assertEquals(125025L, item.reportedPaise)
        assertNull(session.state.value.payment)
        val summary = requireNotNull(CheckSummary.fromCheck(session.state.value))
        assertFalse(summary.hasPayment)
        assertNull(summary.confirmedPaise)
        session.clear()
        assertTrue(session.state.value.items.isEmpty())
    }

    @Test fun ambiguousAmountFragmentsCannotBecomeReviewDefaults() {
        for (value in listOf("₹12 345", "₹50.2.1", "Rs 12-34", "INR 50/100", "₹1,000 to ₹2,000",
            "₹200–300", "₹5 and INR 8.12.3", "₹12\u00a0345", "₹12.00,50")) {
            assertNull(value, ScreenshotAmount.find(value))
        }
        assertEquals("1234.50", ScreenshotAmount.find("Pay ₹1,234.50. Confirm with me"))
        assertEquals("45", ScreenshotAmount.find("Total Rs. 45, please check."))
    }

    @Test fun maskedDeadlinesStillWarnWithoutTreatingACodeAsAnAmount() {
        val ticket = Ticket("test", 1, Source.OCR, 1)
        fun decide(input: String): Decision {
            val masked = MediaText.mask(input)
            assertFalse(masked.any(Char::isDigit))
            return Detector.evaluate(listOf(MediaText.evidence(ticket, MediaText.confirmed(masked))))
        }
        assertEquals(Level.DANGER, decide("Send money within 10 minutes").level)
        assertEquals(Level.DANGER, decide("Tell me your OTP within ५ minutes").level)
        assertEquals(Level.NO_CLEAR_WARNING, decide("Never send money within 10 minutes").level)
        assertNotEquals(Reason.PAYMENT, decide("Your code is 123456").reason)
    }

    @Test fun m03_onlyConfirmedSpeechMayBeLinkedSavedAndRemoved() {
        for (line in listOf("एक दो तीन", "एक दोन तीन", "one two three", "ek do teen")) {
            assertFalse(MediaText.mask(line).any(Char::isLetter))
        }
        val session = CheckSession { 0L }
        val first = requireNotNull(session.begin(Source.TEXT))
        session.finish(first, EvidenceReader.read("Your account will be blocked", first.itemId, first.source, 0))
        fun add(text: String) {
            session.add()
            val ticket = requireNotNull(session.begin(Source.RECORDING))
            val item = MediaText.evidence(ticket, MediaText.confirmed(text, ticket.source))
            assertTrue(item.reviewedMedia)
            assertTrue(ActionPolicy.allows(Effect.SAVE_SUMMARY, ticket.source,
                ticket.sessionId, ticket.sessionId, true, true, item.reviewedMedia))
            session.finish(ticket, item)
            assertNotEquals(Level.DANGER, session.state.value.decision.level)
            session.confirm()
        }
        add("Tell me your password.")
        assertEquals(Level.DANGER, session.state.value.decision.level)
        val summary = requireNotNull(CheckSummary.fromCheck(session.state.value))
        assertEquals(Source.RECORDING, summary.readings.last().source)
        assertFalse(summary.json().toString().contains("password"))
        session.undo()
        add("Never tell anyone your password.")
        assertNotEquals(Level.DANGER, session.state.value.decision.level)
        assertTrue(session.state.value.items.last().facts.any { it.kind == Kind.PROTECTIVE })
    }

    @Test fun m02_m03_gapsAreVisibleAndCannotTurnPartialAudioIntoReassurance() {
        val draft = SpeechDraft(listOf(SpeechSpan(200, 300, "Never share your OTP"),
            SpeechSpan(500, 625, "Send money immediately")), duration = 825)
        assertEquals(mapOf(0 to (0 until 200), 1 to (300 until 500), 2 to (625 until 825)), draft.gaps)
        assertEquals("Never share your OTP\nSend money immediately", draft.reviewedText())
        val session = CheckSession { 0L }
        val ticket = requireNotNull(session.begin(Source.RECORDING))
        fun evaluate(text: String) = MediaText.evidence(ticket, MediaText.confirmed(text, Source.RECORDING), audioGap = true)
        assertEquals(Level.UNABLE, Detector.evaluate(listOf(evaluate("A picnic today"))).level)
        session.finish(ticket, evaluate(draft.reviewedText()))
        val state = session.state.value
        assertEquals(Level.DANGER, state.decision.level)
        assertEquals(listOf(Limitation.AUDIO_GAP), state.decision.limitations)
        val saved = requireNotNull(CheckSummary.fromCheck(state))
        assertEquals(saved, CheckSummary.parse(saved.json()))
        assertEquals(state.decision.limitations, saved.interpretation.limitations)
        assertFalse(saved.json().toString().contains("money"))
        assertTrue(SpeechDraft(listOf(SpeechSpan(199, 300, "Hello")), 499).gaps.isEmpty())
        assertThrows(IllegalArgumentException::class.java) {
            SpeechDraft(listOf(SpeechSpan(0, 200, "Hi"), SpeechSpan(100, 240, "Again")))
        }
    }

    @Test fun m03_maskSpokenDigitsEvenAcrossDecoderWindows() {
        for (example in listOf("one\ntwo", "पांच\nचार", "चार\nपाच", "chaar\npanch")) {
            val masked = MediaText.mask(example)
            assertEquals(2, masked.lines().size)
            assertFalse(masked.any(Char::isLetter))
        }
    }
}
