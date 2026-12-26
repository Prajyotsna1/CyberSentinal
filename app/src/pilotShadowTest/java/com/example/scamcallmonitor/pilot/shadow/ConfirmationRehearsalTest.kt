package com.example.scamcallmonitor.pilot.shadow

import org.junit.Assert.*
import org.junit.Test

/**
 * Test-only model of L3 confirmation. No Android adapter, provider handle or command.
 * A shadow result is never an authorization. Model the controlled phase separately.
 */
private class ConfirmationRehearsal(private val original: ShadowChecks, private val clock: () -> Long) {
    enum class Result { READY, WAITING, MANUAL_ONLY, BOTH_CONFIRMED }
    enum class Side { LOCAL, REMOTE }
    class Receipt(val session: ShadowSession, val owner: ShadowOwner)
    private var receipt: Receipt? = null
    private val confirmations = mutableSetOf<Side>()
    private var expires = 0L
    var requests = 0
        private set
    var result = Result.READY
        private set

    fun cancel() {
        if (result == Result.READY) result = Result.MANUAL_ONLY
    }

    fun simulate(current: ShadowChecks, accepted: Boolean): Receipt? {
        if (result != Result.READY) return null
        result = Result.MANUAL_ONLY
        val now = clock()
        if (current != original || !current.eligible(now)) return null
        requests++
        if (!accepted) return null
        result = Result.WAITING
        expires = now + 10_000
        return Receipt(current.session, current.owner).also { receipt = it }
    }

    fun tick() {
        if (result == Result.WAITING && clock() >= expires) result = Result.MANUAL_ONLY
    }

    fun terminal(token: Receipt, side: Side) {
        tick()
        if (result != Result.WAITING || token !== receipt) return
        confirmations.add(side)
        if (confirmations.size == 2) result = Result.BOTH_CONFIRMED
    }
}

class ConfirmationRehearsalTest {
    @Test fun aSingleAcceptanceNeedsTwoMatchingEndpointsEvenAfterLateKeep() {
        val trial = Trial()
        val model = ConfirmationRehearsal(trial.checks) { trial.now }
        val token = requireNotNull(model.simulate(trial.checks, true))
        model.cancel() // An accepted request cannot be undone.
        assertNull(model.simulate(trial.checks, true))
        model.terminal(token, ConfirmationRehearsal.Side.REMOTE)
        model.terminal(token, ConfirmationRehearsal.Side.REMOTE)
        val forged = ConfirmationRehearsal.Receipt(token.session, token.owner)
        model.terminal(forged, ConfirmationRehearsal.Side.LOCAL)
        val other = Trial()
        val replacement = ConfirmationRehearsal(other.checks) { other.now }
        val wrong = requireNotNull(replacement.simulate(other.checks, true))
        model.terminal(wrong, ConfirmationRehearsal.Side.LOCAL)
        assertEquals(ConfirmationRehearsal.Result.WAITING, model.result)
        model.terminal(token, ConfirmationRehearsal.Side.LOCAL)
        assertEquals(ConfirmationRehearsal.Result.BOTH_CONFIRMED, model.result)
        assertEquals(1, model.requests)
    }

    @Test fun denialTimeoutOrLateConfirmationAlwaysStayManual() {
        for (accepted in listOf(false, true)) with(Trial()) {
            val model = ConfirmationRehearsal(checks) { now }
            val token = model.simulate(checks, accepted)
            if (token != null) {
                model.terminal(token, ConfirmationRehearsal.Side.LOCAL)
                now = 10_000
                model.terminal(token, ConfirmationRehearsal.Side.REMOTE)
            }
            assertEquals(ConfirmationRehearsal.Result.MANUAL_ONLY, model.result)
            assertNull(model.simulate(checks, true))
            assertEquals(1, model.requests)
        }
    }

    @Test fun exclusionOrCancellationBeforeAcceptanceNeverCreatesAReceipt() = with(Trial()) {
        for (current in listOf(checks, checks.copy(session = ShadowSession()), checks.copy(owner = ShadowOwner()),
            checks.copy(eligibility = CallEligibility.PROTECTED), checks.copy(remoteConsent = false),
            checks.copy(localConsent = false), checks.copy(permit = null))) {
            val model = ConfirmationRehearsal(checks) { now }
            if (current === checks) model.cancel()
            assertNull(model.simulate(current, true))
            assertNull(model.simulate(checks, true))
            assertEquals(0, model.requests)
        }
    }
}
