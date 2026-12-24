package com.example.scamcallmonitor.pilot

import com.example.scamcallmonitor.detection.check.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Test

class PilotCallTest {
    private val check = Readiness("wired", true, true, true, true)
    private var time = 0L
    private fun CoroutineScope.connect(): Pair<PilotEndpoint, PilotEndpoint> {
        val room = PilotCall(this) { time }
        val peer = room.join()!!
        room.caller.agree(check)
        peer.agree(check)
        return room.caller to peer
    }
    private fun frame(first: Long, n: Int = 1600, text: String? = null, final: Boolean = true,
                      start: Long = first) = AudioPair(first, ShortArray(n) { 400 }, ShortArray(n) { 500 }) {
        text?.let { Speech(start, first + n, text, final) }
    }
    private suspend fun PilotEndpoint.flush() = withTimeout(4_000) { status.first { it.pending == 0 } }

    @Test fun invitationExpiresOnceAndOneClientCannotSupplyBothVotes() = runBlocking {
        val expired = PilotCall(this) { time }
        time = 60_000
        assertNull(expired.join())
        val room = PilotCall(this) { time }
        val host = room.caller
        host.agree(check)
        val peer = room.join()!!
        assertNull(room.join())
        host.agree(check)
        host.agree(check)
        val audio = frame(0, text = Example.TRANSFER.script)
        host.receive(audio)
        assertTrue(audio.remote.all { it == 0.toShort() })
        assertEquals(Coverage.CONSENT, host.status.value.coverage)
        peer.withdraw()
        peer.agree(check)
        assertEquals(Loss.DECLINED, host.status.value.loss)
        assertEquals(Coverage.STOPPED, peer.status.value.coverage)
        host.end()
        assertEquals(Coverage.ENDED, peer.status.value.coverage)
    }

    @Test fun readinessAndRouteLossAffectBothClientsAndNeverReactivate() = runBlocking {
        for ((bad, reason) in listOf(check.copy(activeOneToOne = false) to Loss.INELIGIBLE,
            check.copy(channelsVerified = false) to Loss.ONE_SIDE, check.copy(modelReady = false) to Loss.MODEL,
            check.copy(foregroundAlerts = false) to Loss.ALERTS, check.copy(route = "speaker") to Loss.ROUTE)) {
            val (a, b) = connect()
            b.verify(bad)
            a.agree(check)
            b.agree(check)
            assertEquals(reason, a.status.value.loss)
            assertEquals(a.status.value, b.status.value)
        }
        val pair = PilotCall(this) { time }
        val remote = pair.join()!!
        remote.agree(check.copy(foregroundAlerts = false))
        assertEquals(Loss.ALERTS, pair.caller.status.value.loss)
    }

    @Test fun remoteFinalsOnlyOverlapsDeduplicatedAndNewDemandWarnsAfterKeep() = runBlocking {
        val (a, b) = connect()
        a.receive(frame(0, text = Example.TRANSFER.script, final = false))
        a.receive(frame(1600, text = Example.ADVICE.script))
        assertEquals(0, a.flush().alerts)
        a.receive(frame(3200, text = Example.TRANSFER.script, start = 1600))
        assertEquals(0, a.flush().alerts)
        a.receive(frame(4800, text = Example.TRANSFER.script))
        val first = a.flush()
        assertEquals(Level.DANGER, first.warning?.level)
        assertEquals(setOf(Kind.SEND_MONEY), first.warning?.demands)
        assertNull(b.status.value.warning)
        a.keep()
        a.receive(frame(6400, text = Example.TRANSFER.script))
        assertNull(a.flush().warning)
        a.receive(frame(8000, text = "Tell me your OTP."))
        assertEquals(2, a.flush().alerts)
        b.withdraw()
        assertNull(a.status.value.warning)
        assertEquals(0, a.status.value.alerts)
        assertEquals(Loss.WITHDRAWN, a.status.value.loss)
    }

    @Test fun pausingBetweenSamplesExpiresEvidenceAndDoesNotDisarmNewWarnings() = runBlocking {
        val (a, _) = connect()
        a.receive(frame(0, text = Example.TRANSFER.script))
        assertEquals(true, a.flush().warning?.bypassWarning)
        time += 60_000
        a.tick()
        assertNull(a.status.value.warning)
        a.receive(frame(1600, text = "Send money."))
        assertEquals(Level.CAUTION, a.flush().warning?.level)
        assertEquals(2, a.status.value.alerts)
        a.end()
        assertEquals(2, a.status.value.alerts)
        assertNull(a.status.value.warning)
    }

    @Test fun warningRequiresAnActualInstructionToBypass() = runBlocking {
        val (a, _) = connect()
        a.receive(frame(0, text = "I am from the bank. Approve the transfer."))
        val warning = a.flush().warning
        assertEquals(Level.DANGER, warning?.level)
        assertEquals(false, warning?.bypassWarning)
    }

    @Test fun pressureAndWarningExpireOnSampleClock() = runBlocking {
        val (a, _) = connect()
        a.receive(frame(0, 16_000, "I am from the bank."))
        a.flush()
        for (second in 1L..59L) {
            a.receive(frame(second * 16_000, 16_000))
            a.flush()
        }
        a.receive(frame(60 * 16_000L, 16_000, "Send money."))
        assertEquals(Level.CAUTION, a.flush().warning?.level)
    }

    @Test fun queueDurationGapAndSingleChannelAreFailClosed() = runBlocking {
        for ((audio, reason) in listOf(frame(1) to Loss.GAP, frame(0, 32_001) to Loss.DELAY,
            AudioPair(0, ShortArray(10), ShortArray(0)) to Loss.ONE_SIDE)) {
            val (a, b) = connect()
            a.receive(audio)
            assertEquals(reason, b.status.value.loss)
            assertTrue(audio.local.all { it.toInt() == 0 })
        }
        val (a, _) = connect()
        val first = frame(0, 32_000)
        a.receive(first)
        a.receive(frame(32_000))
        assertEquals(Loss.DELAY, a.status.value.loss)
        assertEquals(0, a.status.value.pending)
        assertTrue(first.remote.all { it.toInt() == 0 })
    }

    @Test fun silenceDecoderFailureAndOneSidedAudioStopWithoutWarning() = runBlocking {
        for (silent in listOf(true, false)) {
            val (a, _) = connect()
            for (i in 0..9) {
                a.receive(AudioPair(i * 16_000L, ShortArray(16_000), ShortArray(16_000) {
                    if (silent) 0 else 900
                }))
                a.flush()
            }
            assertEquals(if (silent) Loss.SILENCE else Loss.ONE_SIDE, a.status.value.loss)
        }
        val (a, b) = connect()
        a.receive(AudioPair(0, ShortArray(500), ShortArray(500)) { error("broken decoder") })
        assertEquals(Loss.MODEL, a.flush().loss)
        assertEquals(Loss.MODEL, b.status.value.loss)
    }

    @Test fun withdrawalAndEndDiscardLateWorkAndCannotAffectANewCall() = runBlocking {
        for (end in listOf(true, false)) {
            val (a, b) = connect()
            val entered = CompletableDeferred<Unit>()
            val resume = CompletableDeferred<Unit>()
            val frame = AudioPair(0, ShortArray(500) { 400 }, ShortArray(500) { 900 }) {
                entered.complete(Unit)
                withContext(NonCancellable) { resume.await() }
                Speech(0, 500, Example.TRANSFER.script, true)
            }
            a.receive(frame)
            withTimeout(2_000) { entered.await() }
            if (end) b.end() else b.withdraw()
            val (new, _) = connect()
            resume.complete(Unit)
            assertEquals(if (end) Coverage.ENDED else Coverage.STOPPED, a.status.value.coverage)
            assertTrue(frame.remote.all { it.toInt() == 0 })
            assertEquals(0, a.status.value.pending)
            assertEquals(0, new.status.value.alerts)
        }
    }

    @Test fun lateFinalCannotPublishEvenIfTimerHasNotRun() = runBlocking {
        val (a, b) = connect()
        a.receive(frame(0, text = Example.TRANSFER.script))
        time += 2_000
        assertEquals(Loss.DELAY, a.flush().loss)
        assertEquals(0, b.status.value.alerts)
    }

    @Test fun tenMinutesOnTheSampleClockRetainOnlyRecentEvidence() = runBlocking {
        val (a, b) = connect()
        for (second in 1L..600L) {
            time = second * 1000
            val message = when (second) {
                30L -> "I am from the bank."
                31L, 600L -> "Please approve the transfer."
                else -> "We can talk again tomorrow."
            }
            val block = frame((second - 1) * 16000, 16000, message)
            a.receive(block)
            val state = a.flush()
            assertEquals(Coverage.CHECKING, state.coverage)
            assertTrue(block.remote.all { it.toInt() == 0 })
            assertTrue(block.local.all { it.toInt() == 0 })
            when (second) {
                31L, 36L, 47L -> assertEquals(Level.DANGER, state.warning?.level)
                91L, 599L -> assertNull(state.warning)
                600L -> {
                    assertEquals(Level.CAUTION, state.warning?.level)
                    assertEquals(2, state.alerts)
                }
            }
        }
        assertEquals(0, b.status.value.alerts)
        a.end()
    }
}
