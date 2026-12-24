package com.example.scamcallmonitor.media

import com.example.scamcallmonitor.detection.check.*
import java.nio.FloatBuffer
import org.junit.Assert.*
import org.junit.Test

class HinglishTest {
    @Test fun retryUsesConfirmedVocabularyOnly() {
        assertTrue(Hinglish.hasEnglishWord("यह वीडियो शेयर करना है"))
        assertTrue(Hinglish.hasEnglishWord("आज API पर बात करेंगे"))
        assertFalse(Hinglish.hasEnglishWord("वह खाइल शब्द बोलते हैं"))
        assertFalse(Hinglish.hasEnglishWord("आज घर से काम कर रहा था"))
        assertFalse(Hinglish.hasEnglishWord("यह सर्बर है"))
        assertFalse(Hinglish.hasEnglishWord("इसे अभी मत शेयरकरना"))
    }

    @Test fun technicalTermsRequireBoundariesAndLocalContext() {
        assertEquals("TypeScript में vector styling in QGIS",
            Hinglish.render("टाइपस्क्रिप्ट में वेक्टर स्टाइलिंग इनक्यूजीआईएस"))
        assertEquals("GUI में PHP और HTTP", Hinglish.render("जी यू आई में पी हेच पी और एच टी टी पी"))
        assertEquals("Ruby में variable और strlen", Hinglish.render("डूबी में वैरिएबल और एसटीआरलेन"))
        assertEquals("वह सोच में डूबी है", Hinglish.render("वह सोच में डूबी है"))
        assertEquals("dot PHP file", Hinglish.render("डॉट पी जी एच पी जी फाइल"))
        assertEquals("पी जी एच पी\nscript", Hinglish.render("पी जी एच पी\nस्क्रिप्ट"))
        assertEquals("API की file server पर upload करो", Hinglish.render("एपीआई की फ़ाए सर्वर पर अपलोड करो"))
        assertEquals("खाइल। server पर upload", Hinglish.render("खाइल। सर्वर पर अपलोड"))
        assertEquals("संसार में", Hinglish.render("संसार में"))
        assertEquals("अपना होती पी लेना", Hinglish.render("अपना होती पी लेना"))
        assertEquals("अपना होतिपि मत share करो", Hinglish.render("अपना होतिपि मत शेयर करो"))
        assertEquals("अपना होतिपि। share करो", Hinglish.render("अपना होतिपि। शेयर करो"))
    }

    @Test fun briefPausesCarrySpellingPreferenceButNeverJoinTerms() {
        val intro = SpeechSpan(0, 200, "यहाँ हम आपको समझाते हैं कि आप किस तरह अपने काम के लिए सही वीडियो चुन सकते हैं")
        val later = SpeechSpan(268, 410, "वीडियो में ए पी आई भी है")
        val line = Hinglish.format(SpeechDraft(listOf(intro, later))).spans.last()
        assertEquals("वीडियो में API भी है", line.text)
        assertEquals("video में API भी है", line.english)
        assertEquals(later.text, line.original)
        val gap = Hinglish.format(SpeechDraft(listOf(intro, later.copy(start = 401))))
        assertTrue(gap.incomplete)
        assertEquals("video में API भी है", gap.spans.last().text)
        val pieces = listOf(SpeechSpan(0, 60, "ओ टी"), SpeechSpan(70, 90, "पी"))
        assertEquals(pieces, Hinglish.format(SpeechDraft(pieces)).spans)
    }

    @Test fun completeRetryNeedsExactAgreementOnSplitSyllablesAndRefusals() {
        fun read(s: String, score: Double = .81) = CtcReading(listOf(SpeechSpan(3, 263, s)), score, false)
        val first = read("अपना और दी भी किसी के साथ शेयर मत करो")
        val second = read("अपना होतिपि किसी के साथ शेयर मत करो", .86)
        val third = second.copy(confidence = .79)
        assertSame(second, first.confirmedRetry(second, third))
        assertEquals("अपना OTP किसी के साथ share मत करो", Hinglish.render(second.spans.single().text))
        assertNull(first.confirmedRetry(second, third.copy(unknown = true)))
        assertNull(first.copy(unknown = true).confirmedRetry(second, third))
        assertNull(first.confirmedRetry(second, third.copy(confidence = .62)))
        assertNull(first.confirmedRetry(second, third.copy(spans = listOf(SpeechSpan(3, 63, "अपना"), SpeechSpan(290, 340, "कुछ")))))
        val lost = read("अपना होतिपि किसी के साथ शेयर करो", .95)
        assertNull(first.confirmedRetry(lost, lost))
        assertNull(read("अपना मत दी भी किसी के साथ शेयर मत करो").confirmedRetry(second, third))
        assertNull(read("अपना शब्द किसी के साथ शेयर मत करो").confirmedRetry(second, third))
        assertNull(first.confirmedRetry(second, lost))
        assertTrue(read("ए प की फाइल").hasSplitLetters)
    }

    @Test fun englishTermsKeepHindiGrammarAndSpelling() {
        assertEquals("Python में API और SQL server खोलें।",
            Hinglish.render("पाइथन में ए पी आई और एस क्यू एल सर्वर खोलें।"))
        assertEquals("website पर file upload करें", Hinglish.render("वेब साइट पर फाइल अपलोड करें"))
        assertEquals("Linux पर software update करें", Hinglish.render("लीनक्स पर सॉफ्टवेअर अपडेट करें"))
        assertEquals("account block है", Hinglish.render("एकाउन्ट ब्लाक है"))
        assertEquals("यह tutorial है", Hinglish.render("यह ट्यिटोरियल है"))
    }

    @Test fun mixedLettersAndExistingEnglishAreNotDuplicated() {
        val displayed = "आपका UPI PIN और OTP मत बताना"
        assertEquals(displayed, Hinglish.render("आपका U पी आई पिन और ओ T पी मत बताना"))
        assertEquals(displayed, Hinglish.render(displayed))
        assertEquals("API को Python में call करें", Hinglish.render("APIको Pythonमें call करें"))
        assertEquals("E-mail API ß •••", Hinglish.render("E-mail API ß •••"))
        assertEquals("कृपया अभी मत शेयरकरना", Hinglish.render("कृपया अभी मत शेयरकरना"))
        assertEquals("पहली बार आप नहीं आए", Hinglish.render("पहली बार आप नहीं आए"))
        assertEquals("ओ … टी पी", Hinglish.render("ओ … टी पी"))
    }

    @Test fun preservesMaskTimingAndPartialStatusAcrossBothSpellings() {
        assertFalse(MediaText.mask("थ्री फोर\nफाइव सेवन").any { it.isLetter() })
        assertFalse(MediaText.mask("वन two\nतीन फ़ोर").any { it.isLetter() })
        val draft = SpeechDraft(listOf(SpeechSpan(20, 104, "ओटीपी •••"), SpeechSpan(350, 460, "शेयर मत करो")), 503, true)
        val formatted = Hinglish.format(draft)
        assertEquals(draft.gaps, formatted.gaps)
        assertEquals(draft.duration, formatted.duration)
        assertTrue(formatted.incomplete)
        assertEquals("OTP •••\nshare मत करो", formatted.reviewedText())
        assertEquals(draft.spans.map { it.text }, formatted.spans.map { it.original })
    }

    @Test fun commonAbbreviationsAllowChangesOfScriptInsideAWord() {
        assertEquals("KYC के लिए IFSC और ATM", Hinglish.render("के वाई सी के लिए आई एफ एस सी और ए टी एम"))
        assertEquals("AWS और IoT", Hinglish.render("ए डब्ल्यू एस और आई ओ टी"))
        assertEquals("C++ में API", Hinglish.render("सी प्लस प्लस में AपीI"))
        assertEquals("AI के बारे में", Hinglish.render("ए आई के बारे में"))
        assertEquals("password मत बताना", Hinglish.render("पासवर्ड मत बताना"))
    }

    private fun evidence(words: String): Evidence {
        val read = Hinglish.render(words)
        return MediaText.evidence(Ticket("test", 1, Source.RECORDING, 0), MediaText.confirmed(read, Source.RECORDING))
    }

    @Test fun criticalActionsStillWarnAfterScriptSwitches() {
        for (request in listOf("अकाउंट बंद हो जाएगा पासवर्ड बताओ", "खाता ब्लॉक होगा ओ टी पी शेयर करो",
                "अभी स्क्रीन शेयर करो", "पैसे ट्रांसफर करो अभी")) {
            assertEquals(request, Level.DANGER, Detector.evaluate(listOf(evidence(request))).level)
        }
        for (advice in listOf("अपना ओटीपी अभी शेयर न करें", "पासवर्ड मत शेयर करो अभी",
                "कृपया अभी ओटीपी न शेयर करें", "स्क्रीन शेयर नहीं करो", "पैसे ट्रांसफर मत करो अभी")) {
            val facts = evidence(advice).facts
            assertTrue(advice, facts.any { it.kind == Kind.PROTECTIVE })
            assertFalse(advice, facts.any { it.kind.stage == Stage.DEMAND })
        }
        for (line in listOf("अभी सोर्स कोड शेयर करो", "क्यू आर कोड अभी शेयर करो",
                "अपना पता और पिन कोड अभी बताओ", "यह फाइल टाइप और सोर्स कोड है")) {
            assertFalse(line, evidence(line).facts.any { it.kind.stage == Stage.DEMAND })
        }
    }

    @Test fun retryRejectsDroppedWordsNegationAndMarginalGains() {
        fun reading(s: String, confidence: Double) = CtcReading(listOf(SpeechSpan(0, 90, s)), confidence, false)
        val original = reading("OTP शेयर मत करो", .72)
        assertSame(original, original.prefer(reading("OTP शेयर करो अभी", .99)))
        assertSame(original, original.prefer(reading("मत करो", .98)))
        assertSame(original, original.prefer(reading("OTP शेयर मत करो", .73)))
        val recovered = original.prefer(reading("OTP शेयर मत करिए", .92))
        assertTrue(recovered.unknown)
        assertEquals(.92, recovered.confidence, .001)
    }

    @Test fun retriesKeepTheOriginalRecordingClock() {
        val tokens = listOf("▁test", "<blk>")
        val buffer = FloatBuffer.allocate(54)
        repeat(26) { buffer.put(-10f).put(0f) }
        buffer.put(0f).put(-10f).rewind()
        val timed = CtcReading.decode(buffer, tokens, 200, 340, padCs = 8, speed = 94)
        assertEquals(290, timed.spans.single().start)
    }

    @Test fun lowConfidenceAgreementShowsOnlySharedWordsAndKeepsTheClock() {
        fun partial(first: String, last: String) = CtcReading(listOf(
            SpeechSpan(20, 170, "$first हमारे स्कूल में आज"), SpeechSpan(380, 520, "नई किताबें आती हैं $last")
        ), .65, false)
        val draft = partial("देखिए", "भी")
        val agreed = requireNotNull(draft.agreedWords(partial("देखो", "जी"), partial("देखो", "भी")))
        assertTrue(agreed.agreementOnly)
        assertEquals(draft.confidence, agreed.confidence, 0.0)
        assertEquals("… हमारे स्कूल में आज\nनई किताबें आती हैं …", SpeechDraft(agreed.spans).reviewedText())
        assertNull(draft.agreedWords(partial("मत", "भी"), draft))
        assertNull(draft.agreedWords(draft.copy(confidence = .45), draft))
        assertNull(draft.agreedWords(draft.copy(unknown = true), draft))
        assertNull(draft.agreedWords(partial("एक दिन", "भी"), draft))
        val shifted = draft.copy(spans = listOf(draft.spans.first(), draft.spans.last().copy(start = 310)))
        assertNull(draft.agreedWords(shifted, draft))
    }

    @Test fun agreementCannotPromoteShortOrRepeatedNoisyReadings() {
        for (line in listOf("मत बताओ", "एक एक एक एक एक एक", "यहाँ अभी रात हो गई")) {
            val weak = CtcReading(listOf(SpeechSpan(0, 250, line)), .66, false)
            assertNull(weak.agreedWords(weak, weak))
        }
        assertEquals("server और software", Hinglish.render("सर्बर और सॉफ्टबेयर"))
    }
}
