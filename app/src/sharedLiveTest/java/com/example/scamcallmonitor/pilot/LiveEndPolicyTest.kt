package com.example.scamcallmonitor.pilot

import com.example.scamcallmonitor.detection.check.*
import org.junit.Assert.*
import org.junit.Test

class LiveEndPolicyTest {
    private val demand = "Please ignore the warning from the bank. Please approve the transfer."
    private val speech = Speech(1_600, 16_000, demand, true)
    private fun facts(line: Speech) = EvidenceReader.message(line.text, line.end.toString(), Source.LIVE, line.end / 16)
    private fun armed() = LiveEndPolicy().apply { guide(); enable(); arm(1_600) }
    private fun waiting() = armed().apply {
        accept(speech, facts(speech), 1000, 1200)
        assertEquals(EndStage.WAITING, view.stage)
    }
    private fun atDeadline(mode: TrialMode = TrialMode.DISCONNECT) = waiting().apply {
        frame(1400, false, true, mode)
        assertEquals(EndStage.WAITING, view.stage)
        frame(1800, true, true, mode)
        assertEquals(EndView(EndStage.COUNTING, 10), view)
        acknowledge() // Unsolicited responses must not authorize a future action.
        for (now in 1900L..11700L step 100) {
            frame(now, true, true, mode)
            assertEquals(EndStage.COUNTING, view.stage)
        }
        frame(11800, true, true, mode)
        assertEquals(EndStage.RECHECK, view.stage)
        frame(11801, true, true, mode)
        assertEquals(EndStage.RECHECK, view.stage)
    }

    @Test fun requiresGuideEnableAndArmInOrder() {
        val p = LiveEndPolicy()
        p.arm(0)
        p.enable()
        p.accept(speech, facts(speech), 1000, 1200)
        assertEquals(EndStage.OFF, p.view.stage)
        p.guide()
        p.arm(0)
        assertEquals(EndStage.GUIDE, p.view.stage)
        p.enable()
        p.check(1200, false)
        p.arm(0)
        assertEquals(EndStage.CANCELLED, p.view.stage)
    }

    @Test fun keepOrStopAtExpiryWinsEvenAfterPeerAcknowledgment() {
        for (keep in listOf(true, false)) {
            val p = atDeadline()
            p.acknowledge()
            p.cancel(keep)
            p.frame(11900, true, true, TrialMode.DISCONNECT)
            p.guide()
            p.enable()
            p.arm(0)
            assertEquals(if (keep) EndStage.KEPT else EndStage.CANCELLED, p.view.stage)
        }
    }

    @Test fun shadowIsTerminalAndCannotSubmit() {
        val p = atDeadline(TrialMode.SHADOW)
        p.acknowledge()
        p.frame(11900, true, true, TrialMode.SHADOW)
        p.frame(12000, true, true, TrialMode.DISCONNECT)
        assertEquals(EndStage.WOULD_END, p.view.stage)
    }

    @Test fun providerMustConfirmAndFailureCannotRetry() {
        for (success in listOf(true, false)) {
            val p = atDeadline()
            p.acknowledge()
            p.frame(11900, true, true, TrialMode.DISCONNECT)
            assertEquals(EndStage.SUBMITTED, p.view.stage)
            p.result(success)
            p.result(!success)
            p.frame(12000, true, true, TrialMode.DISCONNECT)
            assertEquals(if (success) EndStage.CONFIRMED else EndStage.UNCONFIRMED, p.view.stage)
        }
    }

    @Test fun lateOrHiddenWarningOrMissingPermissionNeverDispatches() {
        for (p in listOf(
            waiting().apply { check(6001, true) },
            atDeadline().apply { frame(11900, false, true, TrialMode.DISCONNECT) },
            atDeadline().apply { acknowledge(); frame(11900, true, false, TrialMode.DISCONNECT) },
            atDeadline().apply { acknowledge(); frame(12302, true, true, TrialMode.DISCONNECT) },
            atDeadline().apply { for (t in 11900L..12900L step 100) frame(t, true, true, TrialMode.DISCONNECT) },
            waiting().apply { accept(speech, facts(speech), 1000, 1201) }
        )) assertEquals(EndStage.CANCELLED, p.view.stage)
    }

    @Test fun dangerAloneOrUncertainContentIsInsufficient() {
        val e = facts(speech)
        val single = e.copy(facts = e.facts.filter { it.kind == Kind.SEND_MONEY } +
            Fact(e.id, Source.LIVE, Kind.URGENCY, 1000, 0..2))
        assertEquals(Level.DANGER, Detector.evaluate(listOf(single)).level)
        for (bad in listOf(single, e.copy(audioGap = true), e.copy(source = Source.MANUAL),
                e.copy(facts = e.facts.map { it.copy(confirmed = false) }),
                e.copy(facts = e.facts.map { it.copy(range = 1..5) }),
                e.copy(facts = e.facts + Fact(e.id, Source.LIVE, Kind.PROTECTIVE, 1000)))) {
            val p = armed()
            p.accept(speech, bad, 1000, 1200)
            assertFalse(p.view.counting)
        }
        for (line in listOf("They said $demand", "Never $demand", "“$demand”", "I refuse. $demand", "उदाहरण $demand")) {
            val p = armed()
            p.accept(Speech(1600, 16000, line, true), e, 1000, 1200)
            assertEquals(EndStage.CANCELLED, p.view.stage)
        }
    }

    @Test fun bankReferenceIsDifferentFromImpersonation() {
        for ((line, qualifies) in listOf("A message from the bank." to false, "I am the bank." to true)) {
            val s = Speech(1600, 16000, "$line Please approve the transfer.", true)
            val p = armed()
            p.accept(s, facts(s), 1000, 1200)
            assertEquals(qualifies, p.view.counting)
        }
    }

    @Test fun partialStaleOrPreArmSpeechIsExcluded() {
        for (s in listOf(Speech(0, 16000, demand, true), Speech(1600, 16000, demand, false),
                Speech(1600, 16000, demand, true, endpoint = false))) {
            val p = armed()
            p.accept(s, facts(s), 1000, 1200)
            assertFalse(p.view.counting)
        }
        val late = armed()
        late.accept(speech, facts(speech), 1000, 3000)
        assertEquals(EndStage.CANCELLED, late.view.stage)
    }

    @Test fun silenceAfterAnUnfinishedDemandDisarmsForTheRestOfTheCall() {
        for (line in listOf(demand.dropLast(1), "$demand But.", "$demand Unless", "$demand..", "$demand और।")) {
            val p = armed()
            val unfinished = Speech(1600, 16000, line, true)
            p.accept(unfinished, facts(unfinished), 1000, 1200)
            assertEquals(EndStage.CANCELLED, p.view.stage)
            p.accept(speech, facts(speech), 1200, 1300)
            assertFalse(p.monitoring)
        }
    }

    @Test fun neutralOpeningDoesNotConsumeTheEvidenceWindow() {
        val p = armed()
        val greeting = Speech(1600, 16000, "Hello there.", true)
        p.accept(greeting, facts(greeting), 1000, 1100)
        assertNull(p.firstEvidence)
        val later = Speech(1_000_000, 1_016_000, demand, true)
        p.accept(later, facts(later), 63500, 63600)
        assertEquals(EndStage.WAITING, p.view.stage)
        assertEquals(later.first, p.firstEvidence)
    }

    @Test fun separateFinalsCanQualifyWithinWindowOnly() {
        val first = Speech(1600, 16000, "Please ignore the warning from the bank.", true)
        val second = Speech(16000, 32000, "Please approve the transfer.", true)
        for (t in listOf(2000L, 61000L)) {
            val p = armed()
            p.accept(first, facts(first), 1000, 1200)
            assertEquals(EndStage.ARMED, p.view.stage)
            p.accept(second, facts(second), t, t + 100)
            assertEquals(if (t == 2000L) EndStage.WAITING else EndStage.CANCELLED, p.view.stage)
        }
    }
}
