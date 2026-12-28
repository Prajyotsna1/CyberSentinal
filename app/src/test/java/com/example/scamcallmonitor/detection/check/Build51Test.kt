package com.example.scamcallmonitor.detection.check

import com.example.scamcallmonitor.detection.PaymentIntent
import com.example.scamcallmonitor.detection.UpiRequest
import com.example.scamcallmonitor.history.CheckSummary
import com.example.scamcallmonitor.media.MediaText
import com.example.scamcallmonitor.media.ScreenshotAmount
import org.junit.Assert.*
import org.junit.Test

class Build51Test {
    private fun read(input: String, source: Source = Source.TEXT) =
        EvidenceReader.read(input, "test", source, 0)

    @Test fun specificReportsAcrossAllLanguagesOpenOnlyTheMatchingChecklist() {
        val cases = mapOf(
            Exposure.SECRET to listOf("I already shared my OTP.", "I gave them my PIN", "I sent my password", "I provided an OTP",
                "मैंने ओटीपी बता दिया।", "मी ओटीपी सांगितला.", "Maine OTP de diya."),
            Exposure.MONEY to listOf("Money was debited.", "I already paid.", "I sent money.",
                "पैसे कट गए।", "मी पैसे पाठवले.", "Paise kat gaye", "Maine paise bhej diye"),
            Exposure.SCREEN to listOf("I shared my screen", "मैंने स्क्रीन शेयर की", "मी स्क्रीन शेअर केली",
                "Maine screen share kar di")
        )
        for ((choice, examples) in cases) for (text in examples) {
            for (source in listOf(Source.TEXT, Source.SHARED)) {
                val item = read(text, source)
                assertEquals(text, setOf(choice), item.recovery)
                assertEquals(Detector.evaluate(listOf(item.copy(recovery = emptySet()))), Detector.evaluate(listOf(item)))
            }
            assertTrue(read(text, Source.LIVE).recovery.isEmpty())
        }
    }

    @Test fun quotesRefusalsAndOrdinaryActionsDoNotSuggestLoss() {
        for (text in listOf("I sent the meeting notes.", "I lost my keys", "I never shared my OTP.",
            "I paid attention", "I already paid attention", "I paid tribute", "I shared my PIN code for delivery", "My account was not debited", "Forwarded\nI already shared my password.",
            "She said “I shared my OTP.”", "“Money was debited.”", "मुझे बताया “मैंने ओटीपी बता दिया”",
            "मैंने पैसे नहीं भेजे", "मैंने फोटो भेज दिया", "मी ओटीपी सांगितला नाही", "मी फोटो पाठवला",
            "उदाहरण. मी पैसे पाठवले.", "Maine OTP nahi diya", "Maine photo bhej diya",
            "Fwd: Maine OTP de diya", "Forwarded message\nमी ओटीपी सांगितला",
            "फ़ॉरवर्ड किया गया\nमैंने ओटीपी बता दिया।", "“Maine OTP de diya”", "“मी पैसे पाठवले.”", "Never share your OTP.", "https://example.invalid/I_paid")) {
            assertTrue(text, read(text).recovery.isEmpty())
        }
    }

    @Test fun recoveryPreservesDangerAndSeparateLinkLimits() {
        val text = "I already paid. I shared my OTP. Now tell me your PIN immediately. https://example.invalid/"
        val item = read(text)
        assertEquals(setOf(Exposure.SECRET, Exposure.MONEY), item.recovery)
        assertEquals(Level.DANGER, Detector.evaluate(listOf(item)).level)
        assertTrue(item.uncheckedLink)
        assertFalse(read("upi://pay?pa=test@invalid&am=20").uncheckedLink)
        assertTrue(read("Order details www.example.invalid").uncheckedLink)
        assertTrue(read("I sent money", Source.PRACTICE).recovery.isEmpty())
    }

    @Test fun confirmedMediaUsesTransientCategoriesAndRejectsInvalidCodes() {
        for (source in listOf(Source.OCR, Source.RECORDING)) {
            val ticket = Ticket("review", 1, source, 0)
            val draft = requireNotNull(MediaText.review("I already shared my OTP.", source))
            assertEquals(setOf(Exposure.SECRET),
                MediaText.evidence(ticket, draft.facts, recovery = draft.recovery).recovery)
            assertFalse(MediaText.evidence(ticket, draft.facts, recovery = intArrayOf(99)).reviewedMedia)
        }
    }

    @Test fun onlyLinkedReviewedAmountsAreComparedInEitherOrder() {
        for (screenshotFirst in listOf(false, true)) for (source in listOf(Source.TEXT, Source.QR)) {
            for ((reading, differs) in listOf("1,000" to false, "1000.00" to false,
                    "1000.01" to true, "999.99" to true, "" to false, "0" to false)) {
                var now = 0L
                val session = CheckSession { now }
                val request = "upi://pay?pa=demo@invalid&am=1000"
                val order = listOf(Source.OCR, source).let { if (screenshotFirst) it else it.reversed() }
                for ((i, kind) in order.withIndex()) {
                    if (i == 1) session.add()
                    val ticket = requireNotNull(session.begin(kind))
                    val item = when (kind) {
                        Source.OCR -> MediaText.evidence(ticket, MediaText.confirmed("I sent money."),
                            ScreenshotAmount.paise(reading), recovery = intArrayOf(Exposure.MONEY.ordinal))
                        Source.QR -> EvidenceReader.payment(ticket.itemId, kind, 0, UpiRequest.parse(request))
                        else -> EvidenceReader.read(request, ticket.itemId, kind, 0)
                    }
                    session.finish(ticket, item)
                    assertFalse(session.state.value.amountConflict)
                }
                session.confirm()
                session.select(PaymentIntent.RECEIVE)
                assertEquals(Reason.MONEY_OUT, session.state.value.decision.reason)
                assertEquals(differs, session.state.value.amountConflict)
                session.select(PaymentIntent.PAY)
                val linked = session.state.value
                assertEquals(differs, linked.amountConflict)
                val saved = requireNotNull(CheckSummary.fromCheck(linked)).json()
                assertFalse(saved.has("paise") || saved.has("recovery") || saved.has("reportedPaise"))
                session.undo()
                assertFalse(session.state.value.amountConflict)
                assertEquals(screenshotFirst, session.state.value.recovery.isNotEmpty())
                now += CheckSession.IDLE_MS
                assertTrue(session.expire())
                assertTrue(session.state.value.recovery.isEmpty())
            }
        }
    }

    @Test fun unknownPaymentAmountOrUnconfirmedReadingCannotCauseConflict() {
        val screenshot = read("receipt", Source.OCR).copy(reportedPaise = 120L, reviewedMedia = true)
        fun check(item: Evidence, suffix: String) = CheckState(0,
            items = listOf(item, read("upi://pay?pa=demo@invalid$suffix"))).amountConflict
        assertFalse(check(screenshot, ""))
        assertFalse(check(screenshot, "&am=3&am=4"))
        assertFalse(check(screenshot.copy(reviewedMedia = false), "&am=8"))
        assertTrue(check(screenshot, "&am=8"))
    }
}
