package com.example.scamcallmonitor.detection.check

import com.example.scamcallmonitor.detection.PaymentIntent
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

data class Ticket(val sessionId: String, val revision: Long, val source: Source, val atMs: Long) {
    val itemId = "$sessionId/$revision"
}

data class CheckState(
    val lastActive: Long,
    val id: String = UUID.randomUUID().toString(),
    val revision: Long = 0,
    val items: List<Evidence> = emptyList(),
    val intent: PaymentIntent = PaymentIntent.UNSURE,
    val adding: Boolean = false,
    val running: Ticket? = null,
    val proposed: Evidence? = null
) {
    val payment get() = items.mapNotNull { it.payment }.singleOrNull()
    val recovery get() = items.flatMap { it.recovery }.toSet()
    val amountConflict: Boolean get() {
        if (items.size != 2) return false
        val requested = payment?.paise ?: return false
        val screenshot = items.singleOrNull {
            it.source == Source.OCR && it.reviewedMedia && it.limitation == null && it.payment == null
        }?.reportedPaise ?: return false
        return requested != screenshot
    }
    val decision get() = Detector.evaluate(items, intent)
}

/** One Home check. All mutations run on the UI thread. Only masked, typed results survive a job. */
class CheckSession(private val elapsedMs: () -> Long) {
    private val mutable = MutableStateFlow(CheckState(elapsedMs()))
    val state = mutable.asStateFlow()
    private val current get() = mutable.value

    fun clear() { mutable.value = CheckState(elapsedMs()) }

    fun expire(): Boolean {
        if (elapsedMs() - current.lastActive < IDLE_MS) return false
        clear()
        return true
    }

    private fun update(next: CheckState) {
        mutable.value = next.copy(lastActive = elapsedMs(), revision = current.revision + 1)
    }

    fun edit() {
        if (!expire()) update(current.copy(running = null, proposed = null))
    }

    fun begin(source: Source): Ticket? {
        if (expire() || current.running != null || current.proposed != null ||
            (current.items.isNotEmpty() && !current.adding)) return null
        val ticket = Ticket(current.id, current.revision + 1, source, elapsedMs())
        update(current.copy(running = ticket))
        return ticket
    }

    fun accepts(ticket: Ticket) = !expire() && current.running == ticket

    fun finish(ticket: Ticket, item: Evidence) {
        if (!accepts(ticket) || item.id != ticket.itemId || item.source != ticket.source) return
        val done = current.copy(running = null)
        when {
            !current.adding -> update(done.copy(items = listOf(item)))
            (current.payment != null || current.items.any { it.paymentIssue != null }) &&
                (item.payment != null || item.paymentIssue != null) -> update(done.copy(
                proposed = Evidence(item.id, item.source, limitation = Limitation.MULTIPLE_PAYMENTS)
            ))
            else -> update(done.copy(proposed = item))
        }
    }

    fun select(intent: PaymentIntent) {
        if (!expire() && current.payment != null && !current.adding) update(current.copy(intent = intent))
    }

    fun add() {
        if (!expire() && current.items.size == 1 && !current.adding) update(current.copy(adding = true))
    }

    fun confirm() {
        if (expire()) return
        val proposed = current.proposed ?: return
        if (proposed.limitation == null) {
            update(current.copy(items = current.items + proposed, proposed = null, adding = false))
        }
    }

    fun cancel() {
        if (!expire()) update(current.copy(adding = false, running = null, proposed = null))
    }

    fun undo() {
        if (expire() || current.items.size != 2) return
        val original = current.items.first()
        update(current.copy(
            items = listOf(original),
            intent = if (original.payment == null) PaymentIntent.UNSURE else current.intent
        ))
    }

    companion object { const val IDLE_MS = 15 * 60 * 1000L }
}
