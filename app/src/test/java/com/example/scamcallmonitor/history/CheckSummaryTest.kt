package com.example.scamcallmonitor.history

import com.example.scamcallmonitor.detection.PaymentIntent
import com.example.scamcallmonitor.detection.check.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class CheckSummaryTest {
    @Test fun s01_structuredProjectionDropsAllQuotesAndIdentifiersInEveryLanguage() {
        for (digits in listOf("one two three", "एक दो तीन", "एक दोन तीन", "ek do teen")) {
            val text = "Account blocked. Tell me your OTP 784301 $digits. 9876543210 name@example.invalid user@bank १२३४"
            val item = EvidenceReader.read(text, "one", Source.SHARED, 0)
            val draft = requireNotNull(CheckSummary.fromCheck(CheckState(0, items = listOf(item))))
            val json = draft.json().toString()
            assertEquals(draft, CheckSummary.parse(JSONObject(json)))
            for (part in listOf(digits, "784301", "9876543210", "user@bank", "name@", "१२३४", "OTP")) {
                assertFalse(json.contains(part))
            }
            assertEquals(Kind.THREAT, draft.readings.first().kind)
            assertEquals(Level.DANGER, draft.interpretation.level)
            val redacted = draft.reviewed(setOf(draft.readings.last()), PaymentIntent.PAY, null)
            assertEquals(Level.CAUTION, redacted.interpretation.level)
            assertEquals(PaymentIntent.UNSURE, redacted.expectation)
        }
    }

    @Test fun s01_amountIsOptInAndDroppingQrRemovesItsAssessmentAndAmount() {
        val text = EvidenceReader.read("Enter PIN for a refund", "one", Source.TEXT, 1)
        val qr = EvidenceReader.read("upi://pay?pa=fixture@invalid&am=2000", "two", Source.QR, 2)
        val draft = requireNotNull(CheckSummary.fromCheck(CheckState(0, items = listOf(text, qr),
            intent = PaymentIntent.RECEIVE)))
        assertNull(draft.confirmedPaise)
        assertFalse(draft.json().toString().contains("fixture"))
        val confirmed = draft.reviewed(draft.readings.toSet(), draft.expectation, qr.payment!!.paise)
        assertEquals(200000L, confirmed.confirmedPaise)
        assertEquals(Reason.MONEY_OUT, confirmed.interpretation.reason)
        val corrected = draft.reviewed(draft.readings.filter { it.item == 1 }.toSet(), draft.expectation, 200000L)
        assertNull(corrected.confirmedPaise)
        assertEquals(Reason.PIN_FOR_RECEIPT, corrected.interpretation.reason)
    }

    @Test fun d08_unavailableAndSimulatedItemsNeverStartASummary() {
        for (source in listOf(Source.PRACTICE, Source.LIVE, Source.OCR, Source.RECORDING)) {
            val item = EvidenceReader.read("Account blocked. Give me your OTP", "one", source, 1)
            assertNull(CheckSummary.fromCheck(CheckState(0, items = listOf(item))))
        }
        assertNull(CheckSummary.fromCheck(CheckState(0)))
    }
}
