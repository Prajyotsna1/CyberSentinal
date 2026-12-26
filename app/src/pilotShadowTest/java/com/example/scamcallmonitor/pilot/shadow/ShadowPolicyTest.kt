package com.example.scamcallmonitor.pilot.shadow

import com.example.scamcallmonitor.detection.check.*
import com.example.scamcallmonitor.pilot.Example
import org.junit.Assert.*
import org.junit.Test

internal class Trial {
    var now = 0L
    val target = ShadowTarget(48, "fixture", "en", "fixture")
    val session = ShadowSession()
    var checks = ShadowChecks(session, ShadowOwner(), target, ShadowPermit(target, 0, 300_000),
        CallEligibility.SINGLE_ACTIVE, localConsent = true, remoteConsent = true, ownsCall = true,
        verifiedRemote = true, completeAudio = true, modelReady = true, foreground = true,
        unlocked = true, accessibleAlerts = true)
    val policy = ShadowPolicy(session, { now }, { checks })
    val phase get() = policy.view.value.phase
    fun arm() {
        policy.walkthrough()
        policy.enable()
        policy.arm()
    }

    fun segment(text: String = Example.TRANSFER.script, end: Long = 100) =
        ShadowSegment(session, end - 100, end, Speaker.REMOTE, true, SpeechContext.DIRECT,
            EvidenceReader.read(text, end.toString(), Source.LIVE, end))

    fun observe(event: ShadowSegment = segment()) {
        now = event.endMs
        policy.observe(event)
    }

    fun display() {
        arm()
        observe()
        policy.tick(true)
        assertEquals(Phase.COUNTING, phase)
    }

    fun advance(ms: Int) {
        repeat(ms / 100) { now += 100; policy.tick(true) }
        if (ms % 100 != 0) { now += ms % 100; policy.tick(true) }
    }

    fun noEnd() {
        advance(12_000)
        assertEquals(0, policy.wouldEnds)
        assertFalse(policy.view.value.warning)
    }
}

class ShadowPolicyTest {
    @Test fun walkthroughEnableAndPerCallArmAreSeparateAndNeverRestored() {
        val first = Trial()
        with(first) {
            policy.enable()
            policy.arm()
            observe()
            assertEquals(Phase.OFF, phase)
            policy.walkthrough()
            policy.arm()
            assertEquals(Phase.WALKTHROUGH, phase)
            policy.enable()
            observe()
            assertEquals(Phase.ENABLED, phase)
            policy.arm()
            assertEquals(Phase.ARMED, phase)
            observe(segment(end = 300))
            policy.tick(true)
            advance(8000)
            assertEquals(2, policy.view.value.seconds)
        }
        with(Trial()) {
            assertEquals(Phase.OFF, phase)
            observe(first.segment())
            noEnd()
            assertEquals(0, policy.countdowns)
        }
    }

    @Test fun visibleAt36sWouldEndOnceBefore47sAndNeverAtTheDeadline() = with(Trial()) {
        arm()
        observe(segment(end = 31_000))
        assertEquals(Phase.WAITING_FOR_DISPLAY, phase)
        now = 35_900
        policy.tick(false)
        assertEquals(0, policy.countdowns)
        now = 36_000
        policy.tick(true)
        assertEquals(10, policy.view.value.seconds)
        advance(9_999)
        assertEquals(1, policy.view.value.seconds)
        advance(1)
        assertEquals(Phase.RECHECK, phase)
        policy.tick(true)
        assertEquals(0, policy.wouldEnds)
        advance(1)
        assertEquals(46_001L, now)
        assertEquals(Phase.WOULD_END, phase)
        policy.arm()
        policy.keep()
        policy.cancel()
        observe(segment(end = 47_000))
        advance(20_000)
        assertEquals(1, policy.countdowns)
        assertEquals(1, policy.wouldEnds)
    }

    @Test fun keepAndStopWinOnEitherSideOfTheExpiryTick() {
        for (keep in listOf(true, false)) for (expiryFirst in listOf(true, false)) with(Trial()) {
            display()
            advance(9_900)
            now += 100
            if (expiryFirst) policy.tick(true)
            if (keep) policy.keep() else policy.cancel()
            policy.tick(true)
            arm()
            observe(segment(end = 10_200))
            noEnd()
            assertEquals(if (keep) Phase.KEPT else Phase.CANCELLED, phase)
            assertEquals(1, policy.countdowns)
        }
    }

    @Test fun sweepExpiryWithAnIrregularFrameClockAndInterruptionsOnBothFrames() {
        // Exercise dispatch scheduling, not detection accuracy. The 31/36/47 case
        // leaves only one second of headroom, even with an exactly timely warning.
        for (step in listOf(16, 33, 80, 99, 100, 151, 333, 499, 500)) {
            for (interrupt in listOf("keep", "withdraw", "route", "none")) {
                for (afterFirstFrame in listOf(false, true)) with(Trial()) {
                    arm()
                    observe(segment(end = 31_000))
                    now = 36_000
                    policy.tick(true)
                    while (now + step < 46_000) {
                        now += step
                        policy.tick(true)
                        assertEquals(0, policy.wouldEnds)
                    }
                    now += step
                    if (afterFirstFrame) policy.tick(true)
                    assertEquals(0, policy.wouldEnds)
                    when (interrupt) {
                        "keep" -> policy.keep()
                        "withdraw" -> checks = checks.copy(remoteConsent = false)
                        "route" -> checks = checks.copy(target = target.copy(route = "changed"))
                    }
                    policy.tick(true)
                    now += step
                    policy.tick(true)
                    assertTrue(now < 47_000)
                    assertEquals(1, policy.countdowns)
                    assertEquals(if (interrupt == "none") 1 else 0, policy.wouldEnds)
                }
            }
        }
    }

    @Test fun preArmEvidenceRepeatedIdsAndOverflowCannotBecomeCurrent() {
        with(Trial()) {
            now = 1_000
            arm()
            observe(segment(end = 1_050))
            noEnd()
        }
        with(Trial()) {
            arm()
            observe(segment("I am from the bank."))
            val replay = segment("Send money.", 200)
            observe(replay.copy(evidence = replay.evidence.copy(id = "100",
                facts = replay.evidence.facts.map { it.copy(itemId = "100") })))
            noEnd()
        }
        with(Trial()) {
            arm()
            repeat(120) { observe(segment("Hello.", (it + 1) * 100L)) }
            assertEquals(Phase.ARMED, phase)
            observe(segment(end = 12_100))
            assertEquals(Phase.CANCELLED, phase)
            noEnd()
        }
    }

    @Test fun allIneligibleCallStatesBlockArmingAndCancelAtFinalRecheck() {
        for (reason in CallEligibility.entries - CallEligibility.SINGLE_ACTIVE) {
            rejectChange { it.copy(eligibility = reason) }
        }
    }

    private fun rejectChange(change: (ShadowChecks) -> ShadowChecks) {
        with(Trial()) {
            checks = change(checks)
            arm()
            assertEquals(Phase.CANCELLED, phase)
        }
        with(Trial()) {
            display()
            advance(10_000)
            val good = checks
            checks = change(checks)
            advance(1)
            checks = good
            assertEquals(Phase.CANCELLED, phase)
            noEnd()
        }
    }

    @Test fun ownershipParticipantConsentCoverageAndDisplayLossInvalidateTheCall() {
        rejectChange { it.copy(session = ShadowSession()) }
        rejectChange { it.copy(ownsCall = false) }
        rejectChange { it.copy(localConsent = false) }
        rejectChange { it.copy(remoteConsent = false) }
        rejectChange { it.copy(verifiedRemote = false) }
        rejectChange { it.copy(completeAudio = false) }
        rejectChange { it.copy(modelReady = false) }
        rejectChange { it.copy(foreground = false) }
        rejectChange { it.copy(unlocked = false) }
        rejectChange { it.copy(accessibleAlerts = false) }
        with(Trial()) {
            display()
            checks = checks.copy(owner = ShadowOwner())
            policy.tick(true)
            noEnd()
        }
    }

    @Test fun onlyExactShortLivedFixtureApprovalCanArmOrSurvive() {
        val target = Trial().target
        for (other in listOf(target.copy(build = 47), target.copy(language = "hi"),
            target.copy(provider = "webrtc"), target.copy(provider = "cellular"),
            target.copy(route = "bluetooth"))) {
            rejectChange { it.copy(target = other) }
            rejectChange { it.copy(target = other, permit = ShadowPermit(other, 0, 300_000)) }
            rejectChange { it.copy(permit = ShadowPermit(other, 0, 300_000)) }
        }
        rejectChange { it.copy(permit = null) }
        rejectChange { it.copy(permit = ShadowPermit(target, 1, 300_000)) }
        rejectChange { it.copy(permit = ShadowPermit(target, 0, 300_001)) }
        with(Trial()) {
            checks = checks.copy(permit = ShadowPermit(target, 0, 10_101))
            display()
            advance(10_000)
            assertEquals(Phase.RECHECK, phase)
            advance(1)
            assertEquals(Phase.CANCELLED, phase)
        }
    }

    @Test fun hiddenClippedLatePausedAndReversedClocksNeverCountAsEnds() {
        with(Trial()) {
            arm()
            observe()
            now += 5001
            policy.tick(true)
            assertEquals(0, policy.countdowns)
            noEnd()
        }
        for (change in listOf(-1, 0, 501, 11_000)) with(Trial()) {
            display()
            now += change
            policy.tick(change != 0)
            noEnd()
        }
    }

    @Test fun partialLocalMixedUncertainQuotedNegatedRefusedOrLateSpeechSuppresses() {
        for (speaker in Speaker.entries - Speaker.REMOTE) with(Trial()) {
            arm()
            observe(segment().copy(speaker = speaker))
            noEnd()
        }
        for (context in SpeechContext.entries - SpeechContext.DIRECT) with(Trial()) {
            arm()
            observe(segment().copy(context = context))
            noEnd()
        }
        with(Trial()) {
            arm()
            observe(segment().copy(final = false))
            noEnd()
        }
        with(Trial()) {
            arm()
            now = 2100
            policy.observe(segment())
            noEnd()
        }
        with(Trial()) {
            arm()
            observe(Trial().segment())
            noEnd()
        }
    }

    @Test fun falseSignalsAndDangerAloneAreInsufficient() {
        for (text in listOf(Example.ADVICE.script, "Tell me your OTP.", "This is the police.",
            "Enter your UPI PIN to get a refund.", "Send money immediately.",
            "Beware. I am from the bank. Send money.", "Never approve the transfer. " + Example.TRANSFER.script,
            "I already paid. " + Example.TRANSFER.script)) with(Trial()) {
            arm()
            observe(segment(text))
            noEnd()
            assertEquals(text, 0, policy.countdowns)
        }
    }

    @Test fun oneDistinctCoerciveOrImpersonationCueWorksAcrossFinalsInEitherOrder() {
        for (demand in listOf("Tell me your OTP.", "Share your PIN.", "Share your screen.",
            "Send money.", "Enter your UPI PIN to get a refund.")) {
            for (reverse in listOf(true, false)) with(Trial()) {
                arm()
                val threat = "Your account will be blocked."
                observe(segment(if (reverse) demand else threat))
                assertEquals(Phase.ARMED, phase)
                observe(segment(if (reverse) threat else demand, end = 201))
                assertEquals(demand, Phase.WAITING_FOR_DISPLAY, phase)
            }
        }
        with(Trial()) {
            arm()
            observe(segment("I am from the bank. Approve the transfer."))
            assertEquals(Phase.WAITING_FOR_DISPLAY, phase)
        }
    }

    @Test fun malformedOrMissingEvidenceAndOverlappingSpansFailClosed() {
        val e = Trial().segment("This is the police. Send money.").evidence
        for (bad in listOf(e.copy(limitation = Limitation.AUDIO_GAP), e.copy(audioGap = true),
            e.copy(source = Source.TEXT), e.copy(facts = emptyList()),
            e.copy(facts = e.facts.map { it.copy(confirmed = false) }),
            e.copy(facts = e.facts.map { it.copy(itemId = "other") }),
            e.copy(facts = e.facts.map { it.copy(source = Source.TEXT) }),
            e.copy(facts = e.facts.map { it.copy(atMs = 99) }),
            e.copy(facts = e.facts.map { it.copy(range = null) }),
            e.copy(facts = e.facts.map { it.copy(range = 0..3) }))) with(Trial()) {
            arm()
            observe(segment().copy(evidence = bad))
            noEnd()
        }
    }

    @Test fun staleReplayedRevisedAndChangedEvidenceCannotCompleteCountdown() {
        with(Trial()) {
            arm()
            observe(segment("This is the police."))
            observe(segment("Send money.", 60_100))
            noEnd()
        }
        with(Trial()) {
            arm()
            observe(segment("This is the police."))
            observe(segment("Send money.", 50_099))
            policy.tick(true)
            advance(10_000)
            assertEquals(Phase.RECHECK, phase)
            advance(1)
            assertEquals(Phase.CANCELLED, phase)
        }
        with(Trial()) {
            arm()
            observe(segment("This is the police."))
            observe(segment("Send money.", 150))
            noEnd()
        }
        with(Trial()) {
            display()
            advance(10_000)
            observe(segment(Example.ADVICE.script, now))
            noEnd()
        }
    }
}
