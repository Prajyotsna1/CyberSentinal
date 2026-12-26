package com.example.scamcallmonitor.phone

import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Test

class PhoneCallsTest {
    // Deliberately equal objects. Lookup by value would hang up the wrong call.
    private data class Line(val label: Int = 0) {
        var state: CallState? = CallState(Phase.ACTIVE, true)
        var callback: (() -> Unit)? = null
        val actions = mutableListOf<Control>()
    }

    private class Provider : CallProvider<Line> {
        var fail = false
        override fun read(call: Line) = call.state
        override fun watch(call: Line, changed: () -> Unit): () -> Unit {
            check(call.callback == null)
            call.callback = changed
            return { call.callback = null }
        }
        override fun send(call: Line, control: Control, digit: Char?) {
            call.actions += control
            if (fail) throw SecurityException()
        }
    }

    @Test fun disconnectOnceAndWaitForTerminalCallbackOnThatObject() = runBlocking {
        val book = PhoneCalls(Provider(), this)
        val a = Line()
        val b = Line()
        book.add(a)
        book.add(b)
        book.add(a)
        val view = book.calls.value.last()
        assertTrue(book.tap(view, Control.END))
        assertFalse(book.tap(view, Control.END))
        assertFalse(book.tap(book.calls.value.last(), Control.END))
        assertEquals(listOf(Control.END), b.actions)
        assertTrue(a.actions.isEmpty())
        b.state = CallState(Phase.DISCONNECTING)
        b.callback!!()
        assertEquals(Request.WAITING, book.calls.value.last().request)
        b.state = CallState(Phase.ENDED)
        b.callback!!()
        assertNull(b.callback)
        assertEquals(1, book.calls.value.size)
        book.clear()
        assertNull(a.callback)
    }

    @Test fun staleRemovalAndReuseCannotTargetReplacement() = runBlocking {
        val book = PhoneCalls(Provider(), this)
        val a = Line()
        book.add(a)
        val old = book.calls.value.single()
        val callback = a.callback!!
        book.remove(a)
        book.add(a)
        a.state = CallState(Phase.HELD)
        callback()
        assertEquals(Phase.ACTIVE, book.calls.value.single().state.phase)
        assertFalse(book.tap(old, Control.END))
        assertFalse(book.tap(book.calls.value.single(), Control.HOLD))
        assertEquals(Phase.HELD, book.calls.value.single().state.phase)
        assertTrue(a.actions.isEmpty())
    }

    @Test fun ownershipAndCapabilityLossDenyTapsEvenBeforeCallback() = runBlocking {
        val book = PhoneCalls(Provider(), this)
        val a = Line()
        book.add(a)
        a.state = CallState(Phase.ACTIVE, false)
        assertFalse(book.tap(book.calls.value.single(), Control.HOLD))
        assertFalse(book.tap(book.calls.value.single(), Control.HOLD))
        assertFalse(book.tap(book.calls.value.single(), Control.TONE, ','))
        assertTrue(book.tap(book.calls.value.single(), Control.TONE, '#'))
        a.state = null
        assertFalse(book.tap(book.calls.value.single(), Control.END))
        assertNull(a.callback)
        assertTrue(book.calls.value.isEmpty())
        assertEquals(listOf(Control.TONE), a.actions)
        book.add(a)
        assertTrue(book.calls.value.isEmpty())
    }

    @Test fun noConfirmationOrExceptionNeverRetries() = runBlocking {
        for (fails in listOf(false, true)) {
            val book = PhoneCalls(Provider().apply { fail = fails }, this, timeoutMs = 5)
            val a = Line()
            book.add(a)
            assertEquals(!fails, book.tap(book.calls.value.single(), Control.END))
            val row = withTimeout(1000) { book.calls.first { it.single().request == Request.UNCONFIRMED } }.single()
            assertFalse(book.tap(row, Control.END))
            assertEquals(listOf(Control.END), a.actions)
            book.clear()
        }
    }

    @Test fun callWaitingPreservesFirstLineAndAllowsManualSwap() = runBlocking {
        val phone = PracticePhone(this)
        val book = phone.registry
        phone.incoming()
        assertFalse(book.tap(book.calls.value.single(), Control.END))
        assertTrue(book.tap(book.calls.value.single(), Control.ANSWER))
        phone.incoming()
        val stale = book.calls.value.first()
        assertTrue(book.tap(book.calls.value.last(), Control.ANSWER))
        assertEquals(Phase.HELD, book.calls.value.first().state.phase)
        assertFalse(book.tap(stale, Control.END))
        assertTrue(book.tap(book.calls.value.first(), Control.RESUME))
        assertEquals(Phase.HELD, book.calls.value.last().state.phase)
        book.clear()
    }

    @Test fun lostOriginalDuringAnswerCannotRedirectItsEndButtonToTheSurvivor() = runBlocking {
        val book = PhoneCalls(Provider(), this)
        val original = Line()
        val waiting = Line().apply { state = CallState(Phase.RINGING) }
        book.add(original)
        val stale = book.calls.value.single()
        book.add(waiting)
        val incoming = book.calls.value.last()
        assertTrue(book.tap(incoming, Control.ANSWER))

        // Telecom can remove the original line before it reports the answer.
        original.state = CallState(Phase.ENDED)
        original.callback!!()
        waiting.state = CallState(Phase.ACTIVE, true)
        waiting.callback!!()
        book.reconcile(listOf(waiting))

        assertFalse(book.tap(stale, Control.END))
        val survivor = book.calls.value.single()
        assertEquals(incoming.id, survivor.id)
        assertSame(waiting, book.current(survivor))
        assertTrue(original.actions.isEmpty())
        assertEquals(listOf(Control.ANSWER), waiting.actions)
        assertTrue(book.tap(survivor, Control.END))
        assertEquals(listOf(Control.ANSWER, Control.END), waiting.actions)
        book.clear()
    }

    @Test fun dialPadAcceptsOnlyPlainNumbers() {
        for (number in listOf("123", "+918765432100")) assertTrue(dialable(number))
        for (number in listOf("", "+", "1+2", "tel:123", "*123#", "1,2", "1;2", "1\n", "1".repeat(16)))
            assertFalse(dialable(number))
    }

    @Test fun simSelectionIsBoundToTheCurrentCallAndPhase() = runBlocking {
        val book = PhoneCalls(Provider(), this)
        val a = Line().apply { state = CallState(Phase.SELECT_ACCOUNT) }
        book.add(a)
        val pending = book.calls.value.single()
        assertSame(a, book.current(pending))
        assertFalse(pending.permits(Control.TONE))
        assertTrue(pending.permits(Control.END))
        a.state = CallState(Phase.DIALING)
        assertNull(book.current(pending))
        val dialing = book.calls.value.single()
        assertTrue(book.tap(dialing, Control.END))
        assertNull(book.current(book.calls.value.single()))
        book.clear()
        book.add(Line().apply { state = CallState(Phase.SELECT_ACCOUNT) })
        assertNull(book.current(pending))
        book.clear()
    }

    @Test fun failedHoldDoesNotDisableAudioForTheSameActiveLine() = runBlocking {
        val book = PhoneCalls(Provider().apply { fail = true }, this)
        val a = Line()
        book.add(a)
        val original = book.calls.value.single()
        assertFalse(book.tap(original, Control.HOLD))
        assertNull(book.current(original))
        val updated = book.calls.value.single()
        assertEquals(Request.FAILED, updated.request)
        assertSame(a, book.current(updated))
        a.state = null
        assertNull(book.current(updated))
        assertNull(a.callback)
    }

    @Test fun rebindingAndRoleLossNeverReviveOldButtons() = runBlocking {
        val provider = Provider()
        val book = PhoneCalls(provider, this)
        val first = Line()
        val replacement = Line()
        book.reconcile(listOf(first, first))
        val stale = book.calls.value.single()
        book.reconcile(listOf(replacement))
        assertNull(first.callback)
        assertFalse(book.tap(stale, Control.END))
        val current = book.calls.value.single()
        book.reconcile(listOf(replacement))
        assertSame(current, book.calls.value.single())
        replacement.state = null
        book.reconcile(listOf(replacement))
        assertNull(replacement.callback)
        assertTrue(book.calls.value.isEmpty())
        replacement.state = CallState(Phase.ACTIVE)
        book.reconcile(listOf(replacement))
        assertFalse(book.tap(current, Control.END))
        assertTrue(replacement.actions.isEmpty())
        book.clear()
    }

    @Test fun emergencyAndCallbackKeepOrdinaryControlsAndBlockLineManagement() {
        for (line in listOf(CallState(Phase.ACTIVE, emergency = true), CallState(Phase.ACTIVE, callback = true))) {
            assertFalse(line.canManage)
            assertTrue(line.permits(Control.END))
            assertTrue(line.permits(Control.TONE))
            assertTrue(line.copy(phase = Phase.RINGING).permits(Control.ANSWER))
        }
    }

    @Test fun conferenceChildRemovalRequiresCapabilityAtTapTime() = runBlocking {
        val book = PhoneCalls(Provider(), this)
        val line = Line().apply { state = CallState(Phase.ACTIVE, participant = true, canRemove = true) }
        book.add(line)
        val old = book.calls.value.single()
        assertFalse(old.permits(Control.TONE))
        line.state = line.state!!.copy(canRemove = false)
        assertFalse(book.tap(old, Control.END))
        assertFalse(book.tap(book.calls.value.single(), Control.END))
        assertTrue(line.actions.isEmpty())
        book.clear()
    }
}
