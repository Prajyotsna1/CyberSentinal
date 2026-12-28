package com.example.scamcallmonitor.detection.check

import com.example.scamcallmonitor.detection.PaymentIntent
import com.example.scamcallmonitor.history.CheckSummary
import com.example.scamcallmonitor.media.MediaText
import org.junit.Assert.*
import org.junit.Test

class Build53Test {
    private fun read(input: String, source: Source = Source.TEXT) = EvidenceReader.read(input, "x", source, 1)
    private fun level(input: String) = Detector.evaluate(listOf(read(input))).level

    @Test fun conditionalPrizesPaidLikesAndInvestmentPitchesRequirePaymentEvidence() {
        for (text in listOf("You won a prize. Pay GST to collect it.",
            "बक्षीस मिळवण्यासाठी शुल्क भरा.", "इनाम पाने के लिए फीस दें।",
            "Like posts to earn. Deposit five hundred rupees.",
            "Prepaid tasks. Pehle 10,000 daalo.", "Daily 4 percent kamao. Pehle 1,00,000 dalo.",
            "Pre-approved loan. Processing fee 2,500 jama karni hogi.",
            "Join our stock advisory group. Invest today.")) {
            assertEquals(text, Reason.ADVANCE_PAYMENT, Detector.evaluate(listOf(read(text))).reason)
            assertTrue(read(text, Source.LIVE).facts.none { it.kind.localOnly })
        }
        for (text in listOf("You won a prize. No fee is required.", "बक्षीस मिळवण्यासाठी पैसे भरू नका.",
            "Never pay GST to release a prize.", "A pre-approved loan is available through your branch.",
            "Do not pay a redelivery charge.", "Avoid sharing codes to avoid suspension.",
            "Your shipment is on hold. Contact the courier.")) {
            assertEquals(text, Level.NO_CLEAR_WARNING, level(text))
        }
        assertEquals(Level.CAUTION, level("Open the link and pay through UPI."))
        assertEquals(Level.DANGER, level("Your parcel is on hold. Tell us your OTP to avoid cancellation."))
        val grouped = "📣 Pehle 1,00,000 dalo."
        assertEquals("pehle 1,00,000 dalo", grouped.substring(read(grouped).facts
            .single { it.kind == Kind.SEND_MONEY }.range!!).lowercase())
    }

    @Test fun offersAndDemandsRemainIndependentAcrossEditsAndConfirmedLinks() {
        val offer = "Guaranteed 15% monthly returns."
        val fee = "Deposit more money."
        assertEquals(Level.CAUTION, level(offer))
        assertEquals(Level.CAUTION, level(fee))
        assertEquals(Level.CAUTION, level("$offer Tell me your PIN."))
        val session = CheckSession { 1L }
        fun add(input: String) {
            val t = requireNotNull(session.begin(Source.TEXT))
            session.finish(t, EvidenceReader.read(input, t.itemId, t.source, t.atMs))
        }
        add(offer)
        session.add()
        add(fee)
        assertEquals(Level.CAUTION, session.state.value.decision.level)
        session.confirm()
        val state = session.state.value
        assertEquals(Reason.ADVANCE_PAYMENT, state.decision.reason)
        val summary = requireNotNull(CheckSummary.fromCheck(state))
        assertEquals(Level.DANGER, summary.interpretation.level)
        for (row in summary.readings) assertEquals(Level.CAUTION,
            summary.reviewed(setOf(row), PaymentIntent.UNSURE, null).interpretation.level)
        assertFalse(summary.json().toString().contains("Guaranteed"))
        session.undo()
        assertEquals(Level.CAUTION, session.state.value.decision.level)
    }

    @Test fun offlineThreatsNeverCreateLivePaymentSignals() {
        val samples = listOf("Guaranteed returns. Invest ₹900.", "Paid tasks. Recharge your wallet.",
            "लोन मंजूर है। बीमा शुल्क भरें।", "नफ्याची हमी. गुंतवणूक करा.", "Payout atka hai. Fee bharo.")
        for (sample in samples) {
            for (source in listOf(Source.TEXT, Source.SHARED, Source.PRACTICE)) {
                val item = read(sample, source)
                assertEquals(sample, Level.DANGER, Detector.evaluate(listOf(item)).level)
                assertFalse(item.toString().contains("900"))
            }
            for (source in listOf(Source.OCR, Source.RECORDING)) {
                val result = MediaText.evidence(Ticket("local", 1, source, 1), MediaText.confirmed(sample, source))
                assertEquals(sample, Level.DANGER, Detector.evaluate(listOf(result)).level)
                assertNull(result.payment)
            }
            val live = read(sample, Source.LIVE)
            assertTrue(live.facts.none { it.kind.localOnly || it.kind == Kind.SEND_MONEY })
        }
    }

    @Test fun warningsQuotesNegativesAndUrlsDoNotTurnIntoDemands() {
        for (text in listOf("Never pay to release your profits.", "Do not recharge your wallet for paid tasks.",
            "Scam example: “Guaranteed returns. Invest ₹400.”", "Don't pay a fee to get a loan.",
            "सावधान “नौकरी पाने के लिए शुल्क दें”", "कमाई निकालने के लिए फीस मत भरें।",
            "कर्ज मिळवण्यासाठी शुल्क भरू नका.", "पैसे काढण्यासाठी कर देऊ नका.",
            "Paid task ke liye deposit mat karo.", "Profit nikalne ke liye tax nahi dena.",
            "See https://test.invalid/guaranteed-returns?pay=money",
            "upi://pay?pa=demo@invalid&tn=Pay%20a%20fee%20to%20get%20a%20loan")) {
            assertTrue(text, read(text).facts.none { it.kind.localOnly || it.stage == Stage.DEMAND })
        }
        assertEquals(Level.DANGER, level("Never share an OTP. But pay a fee to get the job."))
        assertEquals(Level.DANGER, level("KYC visit your branch. Tell me your PIN right away."))
    }

    @Test fun separatePaymentDirectionAndThreatPrecedenceSurviveNewRules() {
        val evidence = read("Move money to a secure account.\nupi://pay?pa=demo@invalid")
        assertEquals(Reason.MONEY_OUT, Detector.evaluate(listOf(evidence), PaymentIntent.RECEIVE).reason)
        assertEquals(Reason.SAFE_TRANSFER, Detector.evaluate(listOf(evidence), PaymentIntent.PAY).reason)
        assertEquals(Reason.PIN_FOR_RECEIPT,
            Detector.evaluate(listOf(read("Guaranteed returns. Pay money. Enter PIN to receive a refund."))).reason)
        val input = "💬 डिलीवरी   चार्ज   तुरंत   भरें।"
        val facts = read(input).facts
        assertEquals("भरें", input.substring(facts.single { it.kind == Kind.SEND_MONEY }.range!!))
        assertEquals("तुरंत", input.substring(facts.single { it.kind == Kind.URGENCY }.range!!))
    }
}
