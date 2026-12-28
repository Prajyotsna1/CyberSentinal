package com.example.scamcallmonitor.detection.check

import com.example.scamcallmonitor.detection.PaymentIntent
import com.example.scamcallmonitor.detection.UpiRequest

enum class Source { MANUAL, TEXT, SHARED, QR, OCR, RECORDING, LIVE, PRACTICE, IMPORTED }
enum class Level { UNABLE, NO_CLEAR_WARNING, CAUTION, DANGER }
enum class Stage { HOOK, AUTHORITY, PRESSURE, ISOLATION, DEMAND }
enum class Kind(val stage: Stage? = null, val localOnly: Boolean = false) {
    MESSAGE, PROTECTIVE, PAYMENT_REQUEST, DISCLOSURE,
    REFUND(Stage.HOOK), SCRIPT(Stage.HOOK), CLAIMED_ROLE(Stage.AUTHORITY),
    THREAT(Stage.PRESSURE), URGENCY(Stage.PRESSURE), SECRECY(Stage.ISOLATION),
    GIVE_CODE(Stage.DEMAND), GIVE_PIN(Stage.DEMAND), SEND_MONEY(Stage.DEMAND),
    SHARE_SCREEN(Stage.DEMAND), PIN_FOR_RECEIPT(Stage.DEMAND), BYPASS_WARNING(Stage.PRESSURE),
    RETURN_PROMISE(Stage.HOOK, true), WITHDRAWAL(Stage.PRESSURE, true), TASK_OFFER(Stage.HOOK, true),
    JOB_OR_LOAN(Stage.HOOK, true), SAFE_ACCOUNT(Stage.HOOK, true), INVESTMENT_OFFER(Stage.HOOK, true),
    PRIZE_OFFER(Stage.HOOK, true)
}

enum class Reason {
    MONEY_OUT, PIN_FOR_RECEIPT, COERCION, SECRET, SCREEN, PAYMENT, MANIPULATION,
    SCRIPT, UNREADABLE, REVIEW_PAYMENT, UNCERTAIN, ADVANCE_PAYMENT, SAFE_TRANSFER, PROMISE
}

enum class Cue { OTP, PIN, CVV, CODE }
enum class Action { STOP, DECLINE, VERIFY, HELP }
enum class Limitation { INVALID_PAYMENT, UNSUPPORTED, TOO_LONG, UNCONFIRMED, INTERRUPTED, SCREENSHOT, AUDIO, AUDIO_GAP, MISSING_SPEECH, MISSING_PACK, MULTIPLE_PAYMENTS }

/** UTF-16 range in the original input. No text, account identifier or secret is stored here. */
data class Fact(
    val itemId: String,
    val source: Source,
    val kind: Kind,
    val atMs: Long,
    val range: IntRange? = null,
    val confirmed: Boolean = true,
    val cue: Cue? = null
) {
    val id = "$itemId/${kind.name}/${range?.first ?: 0}"
    val stage get() = kind.stage
}

data class Evidence(
    val id: String,
    val source: Source,
    val facts: List<Fact> = emptyList(),
    val payment: UpiRequest? = null,
    val limitation: Limitation? = null,
    val reviewedMedia: Boolean = false,
    // Temporary user correction. Never creates a payment, enters a summary or determines direction.
    val reportedPaise: Long? = null,
    val audioGap: Boolean = false,
    // The surrounding message was readable, but no payment could be extracted from its link(s).
    val paymentIssue: Limitation? = null,
    // Optional, in-memory guidance only. Excluded from verdicts, history and reports.
    val recovery: Set<Exposure> = emptySet(),
    val uncheckedLink: Boolean = false
)

data class Decision(
    val level: Level,
    val reason: Reason,
    val actions: List<Action>,
    val factIds: List<String>,
    val limitations: List<Limitation>,
    val ruleVersion: String = "dec-2.6.0"
) {
    val ruleId get() = reason.name
}

/** Pure precedence rules. Re-evaluate the remaining items after every removal or intent change. */
object Detector {
    private val coercion = setOf(Kind.THREAT, Kind.SECRECY, Kind.CLAIMED_ROLE, Kind.URGENCY, Kind.BYPASS_WARNING)
    private val advancePayment = setOf(Kind.RETURN_PROMISE, Kind.WITHDRAWAL, Kind.TASK_OFFER, Kind.JOB_OR_LOAN,
        Kind.INVESTMENT_OFFER, Kind.PRIZE_OFFER)
    private val demands = setOf(Kind.GIVE_CODE, Kind.GIVE_PIN, Kind.SEND_MONEY, Kind.SHARE_SCREEN)

    fun evaluate(items: List<Evidence>, expectation: PaymentIntent = PaymentIntent.UNSURE): Decision {
        val all = items.filter { it.limitation == null }.flatMap { item ->
            item.facts.filter { it.itemId == item.id && it.source == item.source }
        }
        val confirmed = all.filter { it.confirmed }.distinctBy { it.id }
        val payments = confirmed.filter { it.kind == Kind.PAYMENT_REQUEST }
        val limits = buildSet {
            items.mapNotNullTo(this) { it.limitation }
            items.mapNotNullTo(this) { it.paymentIssue }
            if (items.any { it.audioGap }) add(Limitation.AUDIO_GAP)
            if (all.any { !it.confirmed }) add(Limitation.UNCONFIRMED)
            if (payments.size > 1) add(Limitation.MULTIPLE_PAYMENTS)
        }.toList()
        fun decision(level: Level, reason: Reason, vararg facts: Fact): Decision {
            val actions = when (level) {
                Level.DANGER -> listOf(Action.STOP, Action.VERIFY)
                Level.CAUTION -> listOf(Action.DECLINE, Action.VERIFY)
                Level.UNABLE -> listOf(Action.HELP)
                Level.NO_CLEAR_WARNING -> listOf(Action.VERIFY)
            }
            return Decision(level, reason, actions, facts.map { it.id }, limits)
        }
        val payment = payments.singleOrNull()
        if (payment != null && expectation == PaymentIntent.RECEIVE) {
            return decision(Level.DANGER, Reason.MONEY_OUT, payment)
        }
        confirmed.firstOrNull { it.kind == Kind.PIN_FOR_RECEIPT }?.let {
            return decision(Level.DANGER, Reason.PIN_FOR_RECEIPT, it)
        }
        val demand = confirmed.firstOrNull { it.kind in demands }
        val cues = confirmed.filter { it.kind in coercion }.distinctBy { it.stage }
        if (demand != null) {
            val pressure = cues.firstOrNull { cue ->
                cue.itemId != demand.itemId || cue.range == null || demand.range == null ||
                    cue.range.last < demand.range.first || demand.range.last < cue.range.first
            }
            if (pressure != null) return decision(Level.DANGER, Reason.COERCION, demand, pressure)
        }
        // These hooks require a separate payment instruction. A promise alone cannot
        // turn an unrelated code or screen request into an automatic action.
        val hook = confirmed.firstOrNull { it.kind == Kind.SAFE_ACCOUNT }
            ?: confirmed.firstOrNull { it.kind in advancePayment }
        val transfer = confirmed.firstOrNull { it.kind == Kind.SEND_MONEY }
        if (hook != null && transfer != null) {
            val reason = if (hook.kind == Kind.SAFE_ACCOUNT) Reason.SAFE_TRANSFER else Reason.ADVANCE_PAYMENT
            return decision(Level.DANGER, reason, transfer, hook)
        }
        if (demand != null) {
            val reason = when (demand.kind) {
                Kind.SHARE_SCREEN -> Reason.SCREEN
                Kind.SEND_MONEY -> Reason.PAYMENT
                else -> Reason.SECRET
            }
            return decision(Level.CAUTION, reason, demand)
        }
        if (cues.size >= 2) return decision(Level.CAUTION, Reason.MANIPULATION, cues[0], cues[1])
        confirmed.firstOrNull { it.kind == Kind.RETURN_PROMISE || it.kind == Kind.WITHDRAWAL }?.let {
            return decision(Level.CAUTION, Reason.PROMISE, it)
        }
        confirmed.firstOrNull { it.kind == Kind.SCRIPT }?.let {
            return decision(Level.CAUTION, Reason.SCRIPT, it)
        }
        if (payment != null) return decision(Level.NO_CLEAR_WARNING, Reason.REVIEW_PAYMENT, payment)
        if (limits.isNotEmpty() || confirmed.isEmpty()) return decision(Level.UNABLE, Reason.UNREADABLE)
        return decision(Level.NO_CLEAR_WARNING, Reason.UNCERTAIN)
    }
}
