package com.example.scamcallmonitor.history

import com.example.scamcallmonitor.detection.PaymentIntent
import com.example.scamcallmonitor.detection.check.Kind
import com.example.scamcallmonitor.detection.check.Source
import java.util.UUID

/** One explicit comparison of local summaries. No stored link, identity matching or change to a verdict. */
internal object InvestmentReview {
    enum class Pattern { EXTRA_PAYMENT, WITHDRAWAL_PROBLEM, NO_SEQUENCE }
    private val offers = setOf(Kind.RETURN_PROMISE, Kind.TASK_OFFER, Kind.INVESTMENT_OFFER)
    val stages = offers + Kind.WITHDRAWAL
    private val relevant = stages + setOf(Kind.SEND_MONEY, Kind.PAYMENT_REQUEST)

    fun cues(row: CheckSummary): List<Kind> = row.readings.map { it.kind }.distinct().filter {
        it in relevant && (it != Kind.PAYMENT_REQUEST || row.expectation != PaymentIntent.PAY)
    }

    fun eligible(row: CheckSummary, now: Long) = row.savedAt in 1..now && now < row.expiresAt &&
        row.readings.none { it.source == Source.IMPORTED || it.audioGap || it.kind == Kind.PROTECTIVE } &&
        cues(row).isNotEmpty()

    /** Null means the selection is no longer valid. Tied save times cannot establish order. */
    fun compare(rows: List<CheckSummary>, selected: Set<UUID>, confirmed: Boolean, now: Long): Pattern? {
        if (!confirmed || selected.size < 2) return null
        val chosen = rows.filter { it.id in selected }
        if (chosen.size != selected.size || chosen.map { it.id }.toSet() != selected ||
            chosen.any { !eligible(it, now) }) return null

        var firstOffer: Long? = null
        var firstBarrier: Long? = null
        var blocked = false
        for (row in chosen.sortedBy { it.savedAt }) {
            val labels = cues(row)
            val afterOffer = firstOffer?.let { row.savedAt > it } == true
            val afterBarrier = firstBarrier?.let { row.savedAt > it } == true
            if ((afterOffer || afterBarrier) && (Kind.SEND_MONEY in labels || Kind.PAYMENT_REQUEST in labels)) {
                return Pattern.EXTRA_PAYMENT
            }
            if (Kind.WITHDRAWAL in labels) {
                if (afterOffer) blocked = true
                if (firstBarrier == null) firstBarrier = row.savedAt
            }
            if (firstOffer == null && labels.any { it in offers }) firstOffer = row.savedAt
        }
        return if (blocked) Pattern.WITHDRAWAL_PROBLEM else Pattern.NO_SEQUENCE
    }
}
