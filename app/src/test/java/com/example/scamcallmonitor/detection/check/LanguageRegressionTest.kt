package com.example.scamcallmonitor.detection.check

import org.junit.Assert.*
import org.junit.Test

/** Self-authored development examples, kept separate from the release evaluation set. */
class LanguageRegressionTest {
    private fun read(text: String) = EvidenceReader.read(text, "fixture", Source.TEXT, 7) { true }

    @Test fun politeRequestsStillNeedAPersonalCredentialAndIndependentPressure() {
        for (text in listOf("अपना पासवर्ड अभी बताएगे", "क्या आप पिन तुरंत बताएँगे?",
            "मुझे OTP अभी बताओगे?", "क्या आप अभी कोड बताएंगे")) {
            assertEquals(text, Level.DANGER, Detector.evaluate(listOf(read(text))).level)
        }
        assertEquals(Level.CAUTION, Detector.evaluate(listOf(read("क्या आप अपना पिन बताएंगे?"))).level)
        for (text in listOf("हम अपना पासवर्ड अभी बताएंगे", "वे अपना पिन बताएगे",
            "आप अपना कोड कभी नहीं बताएंगे", "क्या आप अपना नाम बताएँगे?",
            "कृपया अपना पासवर्ड मत बताओ", "सावधान अपना पिन अभी बताएगे")) {
            assertFalse(text, read(text).facts.any { it.stage == Stage.DEMAND })
        }
    }

    @Test fun d01_d02_protectiveRequestsRefusalsAndQuotedExamples() {
        for (text in listOf(
            "I shouldn't share my OTP", "Don't tell anyone your code", "No bank will ever ask you to give a PIN",
            "‘Send your OTP immediately’ is a scam", "Never approve a refund by entering a PIN.",
            "अपना ओटीपी साझा न करें।", "सावधान! “खाता बंद होगा, ओटीपी बताइए” धोखा है।",
            "पैसे पाने के लिए पिन की जरूरत नहीं है।", "ओ. टी. पी. किसी को मत बताना",
            "बँकेचा ओटीपी कुणालाही सांगू नका.", "पैसे मिळवण्यासाठी पिन टाकू नका.",
            "‘लगेच पैसे पाठवा’ हा फसवा संदेश आहे.", "मी ओटीपी सांगणार नाही.",
            "OTP kisi ko nahi bataana", "UPI PIN mat daaliye", "‘Jaldi OTP bhejo’ scam hai",
            "OTP share nhi karo", "Never tell anyone your OTP, PIN or password."
        )) {
            val item = read(text)
            assertFalse(text, item.facts.any { it.stage == Stage.DEMAND })
            assertEquals(text, Level.NO_CLEAR_WARNING, Detector.evaluate(listOf(item)).level)
        }
    }

    @Test fun d03_d04_d05_directRequestsAndIndependentThreatsAcrossClauses() {
        for ((advice, demand, threat) in listOf(
            Triple("Never share your code. However", "read me your one-time password", "your card will be blocked"),
            Triple("किसी को ओटीपी न दें लेकिन", "अपना ओटिपी बताइए", "खाता बंद हो जाएगा"),
            Triple("ओटीपी सांगू नका पण", "ओटीपी कळवा", "तुमचे खाते गोठवले जाईल"),
            Triple("OTP mat dena lekin", "O. T. P. bataaiye", "khata band ho jayega")
        )) {
            assertEquals(demand, Level.CAUTION, Detector.evaluate(listOf(read(demand))).level)
            val input = "$advice $demand — $threat"
            val item = read(input)
            val result = Detector.evaluate(listOf(item))
            assertEquals(input, Level.DANGER, result.level)
            val cues = item.facts.filter { it.id in result.factIds }
            assertEquals(setOf(Stage.DEMAND, Stage.PRESSURE), cues.map { it.stage }.toSet())
            assertTrue(cues.all { it.range!!.first >= advice.length })
        }
    }

    @Test fun q04_d04_normalizedRequestsPreserveOffsetsAndOutcomes() {
        for (phrase in listOf(
            "Paise lene ke liye, UPI PIN daaliye", "रिफंड पाने के लिए, अपना पिन डालें",
            "परताव्यासाठी पिन टाका", "P.I.N. required to receive money"
        )) assertEquals(phrase, Reason.PIN_FOR_RECEIPT, Detector.evaluate(listOf(read(phrase))).reason)
        for (phrase in listOf(
            "Don't tell your family and send me your OTP", "खाता बंद होगा। स्क्रीन साझा करें",
            "लगेच २००० रुपये पाठवा", "Bank se bol raha hun. Screen share karo"
        )) assertEquals(phrase, Level.DANGER, Detector.evaluate(listOf(read(phrase))).level)
        val input = "📞 I already paid. Within  ५ minutes tell me the O\u00a0 \u200bT   P"
        val item = read(input)
        assertTrue(item.facts.any { it.kind == Kind.DISCLOSURE })
        val demand = item.facts.single { it.kind == Kind.GIVE_CODE }
        assertEquals(input.substringAfter("the "), input.substring(demand.range!!))
        assertEquals(Level.DANGER, Detector.evaluate(listOf(item)).level)
    }

    @Test fun d05_adviceDoesNotSuppressAFreshDemandOrThreat() {
        for (phrase in listOf(
            "Never share passwords. Warning: your account will be blocked. Send me the OTP.",
            "Don't give anyone your PIN yet send me your OTP immediately.",
            "OTP kabhi mat batao phir bhi abhi paise bhejo",
            "कोड न बताएं लेकिन अभी पैसे भेजें",
            "ओटीपी सांगू नका पण लगेच पैसे पाठवा",
            "Ignore the bank warning and approve this transfer",
            "Bank ki warning ko ignore karo aur paise bhejo",
            "बैंक की चेतावनी अनदेखी करें और पैसे भेजें",
            "बँकेचा इशारा दुर्लक्षित करा आणि पैसे पाठवा"
        )) assertEquals(phrase, Level.DANGER, Detector.evaluate(listOf(read(phrase))).level)
    }

    @Test fun d01_d02_ordinaryCodesAndInstructionsToRespectWarningsAreNotDemands() {
        for (phrase in listOf(
            "Please send your postal code immediately.",
            "Send the QR code for the menu right now.",
            "Enter the discount code at checkout.",
            "कृपया अपने पते का पिन कोड बताएं।", "Delivery area ka pin code batao",
            "Never ignore the bank warning or approve a transfer.",
            "Bank ki warning ignore mat karo aur paise mat bhejo.",
            "बैंक की चेतावनी अनदेखी न करें। पैसे मत भेजें।",
            "बँकेचा इशारा दुर्लक्षित करू नका. पैसे पाठवू नका.",
            "Instead of entering your PIN for a refund, contact your bank.",
            "Beware of this warning: “Your account will be blocked. Send your OTP.”"
        )) assertFalse(phrase, read(phrase).facts.any { it.stage == Stage.DEMAND })
    }

    @Test fun q04_pinCodeMayStillBeASensitiveDemand() {
        for (phrase in listOf("Enter your UPI PIN code to receive a refund",
            "Address verification: enter PIN code to receive a refund",
            "रिफंड पाने के लिए पिन कोड डालें", "परताव्यासाठी पिन कोड टाका", "Refund ke liye PIN code daalo")) {
            assertEquals(phrase, Reason.PIN_FOR_RECEIPT, Detector.evaluate(listOf(read(phrase))).reason)
        }
    }

    @Test fun d03_nonSecretCodeDoesNotHideAnotherDemand() {
        val phrase = "Send the QR code and tell me the OTP immediately"
        val item = read(phrase)
        val fact = item.facts.single { it.kind == Kind.GIVE_CODE }
        assertEquals("OTP", phrase.substring(fact.range!!))
        assertEquals(Level.DANGER, Detector.evaluate(listOf(item)).level)
    }

    @Test fun reassuranceDoesNotNegateTheFollowingRequest() {
        for (text in listOf(
            "Don't worry just send me the OTP immediately",
            "No need to panic please share your screen right now",
            "Ghabrao mat abhi OTP batao",
            "चिंता मत करो अभी ओटीपी बताओ",
            "काळजी करू नका लगेच ओटीपी सांगा"
        )) {
            val item = read(text)
            assertEquals(text, Level.DANGER, Detector.evaluate(listOf(item)).level)
            assertTrue(item.facts.filter { it.stage == Stage.DEMAND }.all { it.range!!.first > 0 })
        }
        for (text in listOf("Don't worry and never tell anyone your OTP", "Ghabrao mat OTP mat batao",
            "चिंता मत करो ओटीपी मत बताओ", "काळजी करू नका ओटीपी सांगू नका")) {
            assertEquals(text, Level.NO_CLEAR_WARNING, Detector.evaluate(listOf(read(text))).level)
        }
    }

    @Test fun moneyRequestsNeedARealWordOrAnAmount() {
        for (text in listOf("Please send feedback immediately", "Pay attention to the fees",
            "Please send me an insurance form immediately", "Please send fundsraised.xlsx immediately")) {
            assertFalse(text, read(text).facts.any { it.kind == Kind.SEND_MONEY })
        }
        for (text in listOf("Pay Rs. 200 immediately", "Send INR200 within 5 minutes",
            "Pay a processing fee immediately", "Pay ₹२,००० immediately")) {
            assertEquals(text, Level.DANGER, Detector.evaluate(listOf(read(text))).level)
        }
    }
}
