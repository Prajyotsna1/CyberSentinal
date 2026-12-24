package com.example.scamcallmonitor.pilot.shadow

import com.example.scamcallmonitor.detection.check.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** These are fixture coordinates. No live provider can be approved by this build. */
internal data class ShadowTarget(val build: Int, val provider: String, val language: String, val route: String)
internal class ShadowPermit(val target: ShadowTarget, val issuedMs: Long, val expiresMs: Long) {
    fun covers(current: ShadowTarget, now: Long) =
        current == target && target.build == 48 && target.provider == "fixture" &&
            target.language == "en" && target.route == "fixture" &&
            issuedMs >= 0 && issuedMs <= now && now < expiresMs && expiresMs - issuedMs <= 300_000
}

internal enum class CallEligibility {
    SINGLE_ACTIVE, UNKNOWN, RINGING, ENDED, HELD, OVERLAPPING, FORWARDED, CONFERENCE,
    EMERGENCY, CALLBACK, PROTECTED, ALLOW_LISTED
}

/** Replace session on any participant change. Tokens have identity equality and no external ID. */
internal class ShadowSession
internal class ShadowOwner
internal data class ShadowChecks(
    val session: ShadowSession,
    val owner: ShadowOwner,
    val target: ShadowTarget,
    val permit: ShadowPermit?,
    val eligibility: CallEligibility,
    val localConsent: Boolean,
    val remoteConsent: Boolean,
    val ownsCall: Boolean,
    val verifiedRemote: Boolean,
    val completeAudio: Boolean,
    val modelReady: Boolean,
    val foreground: Boolean,
    val unlocked: Boolean,
    val accessibleAlerts: Boolean
) {
    fun eligible(now: Long) = eligibility == CallEligibility.SINGLE_ACTIVE && localConsent &&
        remoteConsent && ownsCall && verifiedRemote && completeAudio && modelReady &&
        foreground && unlocked && accessibleAlerts && permit?.covers(target, now) == true
}

internal enum class Speaker { REMOTE, LOCAL, MIXED, UNKNOWN }
internal enum class SpeechContext { DIRECT, NEGATED, QUOTED, REFUSAL, UNCERTAIN }

/** A reviewed synthetic segment, on the same elapsed clock as the display. No transcript. */
internal data class ShadowSegment(
    val session: ShadowSession,
    val startMs: Long,
    val endMs: Long,
    val speaker: Speaker,
    val final: Boolean,
    val context: SpeechContext,
    val evidence: Evidence
)

internal enum class Phase {
    OFF, WALKTHROUGH, ENABLED, ARMED, WAITING_FOR_DISPLAY, COUNTING, RECHECK,
    KEPT, CANCELLED, WOULD_END
}
internal data class ShadowView(val phase: Phase = Phase.OFF, val seconds: Int = 0) {
    val warning get() = phase == Phase.WAITING_FOR_DISPLAY || phase == Phase.COUNTING || phase == Phase.RECHECK
}

/**
 * One serialized, single-use trial. Re-read current conditions inside the same event as
 * the decision. The only terminal output is an in-memory observation, never a command.
 */
internal class ShadowPolicy(
    private val session: ShadowSession,
    private val elapsed: () -> Long,
    private val readChecks: () -> ShadowChecks
) {
    private val mutable = MutableStateFlow(ShadowView())
    val view = mutable.asStateFlow()
    private val phase get() = mutable.value.phase
    private var armed: ShadowChecks? = null
    private var armedAt = 0L
    private val window = ArrayDeque<Evidence>()
    private var previousEnd = 0L
    private var lastTime = 0L
    private var deadline = 0L
    private var displayBy = 0L
    private var lastVisible = 0L
    var countdowns = 0
        private set
    val wouldEnds get() = if (phase == Phase.WOULD_END) 1 else 0

    fun walkthrough() {
        if (phase == Phase.OFF) mutable.value = ShadowView(Phase.WALKTHROUGH)
    }

    fun enable() {
        if (phase == Phase.WALKTHROUGH) mutable.value = ShadowView(Phase.ENABLED)
    }

    fun arm() {
        if (phase != Phase.ENABLED) return
        val now = elapsed()
        val checks = readChecks()
        if (checks.session !== session || !checks.eligible(now)) return cancel()
        armed = checks
        armedAt = now
        lastTime = now
        mutable.value = ShadowView(Phase.ARMED)
    }

    fun keep() = finish(Phase.KEPT)
    fun cancel() = finish(Phase.CANCELLED)

    private fun finish(result: Phase) {
        if (phase == Phase.WOULD_END || phase == Phase.CANCELLED || phase == Phase.KEPT) return
        armed = null
        window.clear()
        deadline = 0
        mutable.value = ShadowView(result)
    }

    private fun current(now: Long): Boolean {
        val checks = readChecks()
        if (now < lastTime || checks != armed || !checks.eligible(now)) return false
        lastTime = now
        while (window.isNotEmpty() && window.first().facts.first().atMs <= now - 60_000) {
            window.removeFirst()
            if (mutable.value.warning) return false
        }
        return true
    }

    fun observe(segment: ShadowSegment) {
        if (armed == null) return
        val now = elapsed()
        val e = segment.evidence
        // Don't extend a countdown with a new/revised segment or reuse pre-arm evidence.
        if (phase != Phase.ARMED || !current(now) || segment.session !== session ||
            segment.startMs < maxOf(armedAt, previousEnd) || segment.endMs <= segment.startMs ||
            segment.endMs > now || now - segment.endMs >= 2_000 ||
            !segment.final || segment.speaker != Speaker.REMOTE || segment.context != SpeechContext.DIRECT ||
            e.source != Source.LIVE || e.limitation != null || e.audioGap || e.paymentIssue != null ||
            e.payment != null || e.facts.isEmpty() || window.size >= 120 || e.id.isBlank() ||
            window.any { it.id == e.id } || e.facts.any {
                it.itemId != e.id || it.source != Source.LIVE || it.atMs != segment.endMs ||
                    !it.confirmed || it.kind == Kind.PROTECTIVE || it.kind == Kind.DISCLOSURE
            }) return cancel()
        previousEnd = segment.endMs
        window.addLast(e.copy(facts = e.facts.toList()))
        if (qualifies()) {
            displayBy = segment.endMs + 5_000
            mutable.value = ShadowView(Phase.WAITING_FOR_DISPLAY)
        }
    }

    private fun qualifies(): Boolean {
        val decision = Detector.evaluate(window)
        if (decision.level != Level.DANGER || decision.limitations.isNotEmpty()) return false
        val facts = window.flatMap { it.facts }
        return facts.any { demand ->
            demand.kind in highHarm && facts.any { cue ->
                cue.kind in corroboration && distinct(demand, cue)
            }
        }
    }

    private fun distinct(demand: Fact, cue: Fact): Boolean {
        val a = demand.range ?: return false
        val b = cue.range ?: return false
        return !a.isEmpty() && !b.isEmpty() && a.first >= 0 && b.first >= 0 &&
            (demand.itemId != cue.itemId || a.last < b.first || b.last < a.first)
    }

    /** A false presentation before the first visible frame never starts the clock.
     * The first frame at expiry only schedules a recheck. A queued Keep/Stop can still
     * win before a later frame, including at exactly the deadline. */
    fun tick(visible: Boolean) {
        if (armed == null) return
        val now = elapsed()
        if (!current(now)) return cancel()
        when (phase) {
            Phase.WAITING_FOR_DISPLAY -> {
                if (now > displayBy) return cancel()
                if (!visible) return
                countdowns++
                lastVisible = now
                deadline = now + 10_000
                mutable.value = ShadowView(Phase.COUNTING, 10)
            }
            Phase.COUNTING, Phase.RECHECK -> {
                if (!visible || now - lastVisible > 500) return cancel()
                lastVisible = now
                when {
                    now < deadline -> mutable.value = ShadowView(Phase.COUNTING, ((deadline - now + 999) / 1000).toInt())
                    phase == Phase.RECHECK && now > deadline ->
                        finish(if (qualifies()) Phase.WOULD_END else Phase.CANCELLED)
                    else -> mutable.value = ShadowView(Phase.RECHECK)
                }
            }
            else -> Unit
        }
    }

    private companion object {
        val highHarm = setOf(Kind.GIVE_CODE, Kind.GIVE_PIN, Kind.PIN_FOR_RECEIPT, Kind.SEND_MONEY, Kind.SHARE_SCREEN)
        val corroboration = setOf(Kind.THREAT, Kind.SECRECY, Kind.CLAIMED_ROLE, Kind.BYPASS_WARNING)
    }
}
