package com.example.scamcallmonitor.history

import com.example.scamcallmonitor.detection.PaymentIntent
import com.example.scamcallmonitor.detection.check.*
import com.example.scamcallmonitor.history.InvestmentReview.Pattern
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.util.UUID

class InvestmentReviewTest {
    private val day = 86_400_000L
    private fun saved(dayNumber: Int, message: String): CheckSummary {
        val item = EvidenceReader.read(message, "test", Source.SHARED, 0)
        val state = CheckState(0, items = listOf(item))
        val row = requireNotNull(CheckSummary.fromCheck(state)).copy(savedAt = day * dayNumber)
        return CheckSummary.parse(JSONObject(row.json().toString()))
    }

    private val offer = saved(1, "Join our private trading group.")
    private val blocked = saved(3, "Your withdrawal is frozen.")
    private val fee = saved(6, "Pay the verification fee.")
    private val rows = listOf(fee, blocked, offer)
    private val ids = rows.map { it.id }.toSet()

    @Test fun consentOrderAndDistinctSelectionsAreRequired() {
        fun compare(vararg items: CheckSummary) =
            InvestmentReview.compare(rows, items.map { it.id }.toSet(), true, day * 7)
        assertNull(InvestmentReview.compare(rows, ids, false, day * 7))
        assertNull(compare(offer, offer))
        assertNull(InvestmentReview.compare(rows, ids + UUID.randomUUID(), true, day * 7))
        assertNull(InvestmentReview.compare(rows.drop(1), ids, true, day * 7))
        assertEquals(Pattern.WITHDRAWAL_PROBLEM, compare(offer, blocked))
        assertEquals(Pattern.EXTRA_PAYMENT, compare(offer, fee))
        assertEquals(Pattern.EXTRA_PAYMENT, compare(blocked, fee))
        assertEquals(Pattern.EXTRA_PAYMENT, compare(offer, blocked, fee))
        for (time in listOf(offer.savedAt, offer.savedAt - 1)) {
            assertEquals(Pattern.NO_SEQUENCE, InvestmentReview.compare(listOf(offer, fee.copy(savedAt = time)),
                setOf(offer.id, fee.id), true, day * 7))
        }
    }

    @Test fun withdrawalLinksAcrossLanguagesWithoutExtendingRetentionOrChangingTheOriginal() {
        val start = saved(1, "हमखास नफा.").also { assertEquals(Kind.RETURN_PROMISE, it.readings.first().kind) }
        val end = saved(23, "पहले पैसे जमा करें।")
        val selected = setOf(start.id, end.id)
        assertEquals(Pattern.EXTRA_PAYMENT, InvestmentReview.compare(listOf(end, start), selected, true, start.expiresAt - 1))
        assertNull(InvestmentReview.compare(listOf(start, end), selected, true, start.expiresAt))
        assertNull(InvestmentReview.compare(listOf(start, end), selected, true, end.savedAt - 1))
        assertEquals(Level.CAUTION, start.interpretation.level)
        assertEquals(Level.CAUTION, end.interpretation.level)
        assertFalse(start.json().toString().contains(end.id.toString()))
    }

    @Test fun incompleteImportedProtectiveOrOrdinaryPaymentsCannotSupplyTheSecondStep() {
        val qr = saved(2, "upi://pay?pa=demo@invalid&am=10")
        fun pair(later: CheckSummary) =
            InvestmentReview.compare(listOf(offer, later), setOf(offer.id, later.id), true, day * 10)
        assertEquals(Pattern.EXTRA_PAYMENT, pair(qr))
        assertNull(pair(qr.copy(expectation = PaymentIntent.PAY)))
        assertNull(pair(saved(3, "Never send money to unlock your profits.")))
        assertNull(pair(fee.copy(readings = listOf(Reading(1, Source.RECORDING, Kind.SEND_MONEY, true)))))
        assertNull(pair(fee.copy(readings = listOf(Reading(1, Source.IMPORTED, Kind.SEND_MONEY)))))
    }
}
