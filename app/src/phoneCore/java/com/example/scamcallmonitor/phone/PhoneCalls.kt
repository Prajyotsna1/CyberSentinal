package com.example.scamcallmonitor.phone

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal enum class Phase { RINGING, SELECT_ACCOUNT, DIALING, ACTIVE, HELD, DISCONNECTING, ENDED, OTHER }
internal enum class Control { ANSWER, DECLINE, HOLD, RESUME, END, TONE }
internal enum class Request { NONE, WAITING, UNCONFIRMED, FAILED }

internal data class CallState(
    val phase: Phase, val canHold: Boolean = false, val simSlot: Int? = null,
    val emergency: Boolean = false, val callback: Boolean = false,
    val participant: Boolean = false, val canSeparate: Boolean = false,
    val canRemove: Boolean = false, val canMerge: Boolean = false, val canSwap: Boolean = false
) {
    val protectedCall get() = emergency || callback
    val canManage get() = !protectedCall && !participant && phase == Phase.ACTIVE
    fun permits(control: Control): Boolean = when (control) {
        Control.ANSWER, Control.DECLINE -> phase == Phase.RINGING
        Control.HOLD -> !participant && phase == Phase.ACTIVE && canHold
        Control.RESUME -> !participant && phase == Phase.HELD && canHold
        Control.END -> (!participant || canRemove) && phase in setOf(Phase.ACTIVE, Phase.HELD, Phase.DIALING, Phase.SELECT_ACCOUNT)
        Control.TONE -> !participant && phase == Phase.ACTIVE
    }
}

internal interface CallProvider<C : Any> {
    /** Null if the provider no longer owns this object or it isn't eligible. */
    fun read(call: C): CallState?
    fun watch(call: C, changed: () -> Unit): () -> Unit
    fun send(call: C, control: Control, digit: Char?)
}

/** Immutable UI snapshot. Never expose a provider object, phone number or reusable list index. */
internal class CallView(val id: Long, val state: CallState, val request: Request = Request.NONE) {
    fun copy(state: CallState = this.state, request: Request = this.request) = CallView(id, state, request)
    fun permits(control: Control) = state.permits(control) && request != Request.WAITING &&
        !(request == Request.UNCONFIRMED && control in listOf(Control.END, Control.DECLINE))
}

/** All lifecycle events, provider callbacks and taps run on the same main dispatcher. */
internal class PhoneCalls<C : Any>(
    private val provider: CallProvider<C>,
    private val scope: CoroutineScope,
    private val timeoutMs: Long = 10_000
) {
    private inner class Entry(val call: C, var view: CallView) {
        var unregister: (() -> Unit)? = null
        var timeout: Job? = null
    }

    private val entries = mutableListOf<Entry>()
    private val views = MutableStateFlow<List<CallView>>(emptyList())
    val calls = views.asStateFlow()
    private var next = 0L

    fun add(call: C) {
        if (entries.any { it.call === call }) return
        val state = read(call) ?: return
        if (state.phase == Phase.ENDED) return
        val entry = Entry(call, CallView(++next, state))
        entries.add(entry)
        try {
            val unsubscribe = provider.watch(call) { refresh(entry) }
            if (entry !in entries) unsubscribe() else {
                entry.unregister = unsubscribe
                refresh(entry)
            }
        } catch (_: RuntimeException) {
            detach(entry)
        }
    }

    fun remove(call: C) { entries.firstOrNull { it.call === call }?.let(::detach) }
    fun clear() = entries.toList().forEach(::detach)

    /** Reconcile with a fresh provider snapshot after a service bind or UI restart. */
    fun reconcile(owned: List<C>) {
        for (entry in entries.toList()) {
            if (owned.none { it === entry.call }) detach(entry) else refresh(entry)
        }
        owned.forEach(::add)
    }

    private fun read(call: C) = try { provider.read(call) } catch (_: RuntimeException) { null }
    private fun publish() { views.value = entries.map { it.view } }

    private fun detach(entry: Entry) {
        if (!entries.remove(entry)) return
        entry.timeout?.cancel()
        runCatching { entry.unregister?.invoke() }
        publish()
    }

    private fun refresh(entry: Entry) {
        if (entry !in entries) return
        val current = read(entry.call)
        if (current == null || current.phase == Phase.ENDED) return detach(entry)
        if (current != entry.view.state) entry.view = entry.view.copy(state = current,
            request = if (entry.view.request == Request.FAILED) Request.NONE else entry.view.request)
        publish()
    }

    /** Resolve extra provider operations (SIM selection and conference controls) on the same dispatcher. */
    fun current(view: CallView): C? {
        val entry = entries.firstOrNull { it.view === view } ?: return null
        refresh(entry)
        return entry.call.takeIf { entry in entries && entry.view === view && view.request != Request.WAITING }
    }

    /** Only the snapshot behind the tapped control can authorize a manual operation. */
    fun tap(view: CallView, control: Control, digit: Char? = null): Boolean {
        val entry = entries.firstOrNull { it.view === view } ?: return false
        if (control == Control.TONE && (digit == null || digit !in "0123456789*#")) return false
        if (control != Control.TONE && digit != null) return false
        refresh(entry)
        if (entry !in entries || entry.view !== view || !view.permits(control)) return false
        val ending = control == Control.END || control == Control.DECLINE
        if (ending) {
            entry.view = view.copy(request = Request.WAITING)
            publish()
            entry.timeout = scope.launch {
                delay(timeoutMs)
                if (entry in entries && entry.view.request == Request.WAITING) {
                    entry.view = entry.view.copy(request = Request.UNCONFIRMED)
                    publish()
                }
            }
        }
        return try {
            provider.send(entry.call, control, digit)
            true // Submission only. A terminal provider event removes the row.
        } catch (_: RuntimeException) {
            if (entry in entries) {
                entry.timeout?.cancel()
                val unconfirmed = ending || entry.view.request == Request.UNCONFIRMED
                entry.view = entry.view.copy(request = if (unconfirmed) Request.UNCONFIRMED else Request.FAILED)
                publish()
            }
            false
        }
    }
}

internal fun dialable(number: String) = number.matches(Regex("""\+?[0-9]{1,15}"""))
