package com.example.scamcallmonitor.pilot.shadow

import android.os.SystemClock
import com.example.scamcallmonitor.BuildConfig
import com.example.scamcallmonitor.detection.check.*
import com.example.scamcallmonitor.pilot.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first

/** Only two bundled, pre-labelled English scripts. No ASR, caller address or external data. */
internal class ShadowTrial(scope: CoroutineScope, private val foreground: () -> Boolean, private val unlocked: () -> Boolean) {
    val call = FixtureCall(scope)
    private val session = ShadowSession()
    private val owner = ShadowOwner()
    private val target = ShadowTarget(BuildConfig.VERSION_CODE, "fixture", "en", "fixture")
    private val started = SystemClock.elapsedRealtime()
    private var permit: ShadowPermit? = ShadowPermit(target, started, started + 300_000)
    val policy = ShadowPolicy(session, SystemClock::elapsedRealtime, ::checks)

    private fun checks(): ShadowChecks {
        val local = call.local.status.value
        val remote = call.peer.status.value
        val checking = local.coverage == Coverage.CHECKING && remote.coverage == Coverage.CHECKING
        return ShadowChecks(session, owner, target, permit,
            if (checking) CallEligibility.SINGLE_ACTIVE else CallEligibility.UNKNOWN,
            localConsent = local.coverage == Coverage.CHECKING, remoteConsent = remote.coverage == Coverage.CHECKING,
            ownsCall = checking, verifiedRemote = checking, completeAudio = checking && local.pending == 0 && remote.pending == 0,
            modelReady = checking, foreground = foreground(), unlocked = unlocked(), accessibleAlerts = checking)
    }

    suspend fun play(example: Example) {
        if (policy.view.value.phase != Phase.ARMED) return
        val start = SystemClock.elapsedRealtime()
        call.replay(example)
        val end = SystemClock.elapsedRealtime()
        val status = call.local.status.first { it.pending == 0 }
        call.peer.status.first { it.pending == 0 }
        val warning = status.warning
        // Require the M5 warning from the completed playback as well as the two facts.
        if (example == Example.TRANSFER && (warning?.level != Level.DANGER ||
                Kind.SEND_MONEY !in warning.demands || !warning.bypassWarning)) return policy.cancel()
        val evidence = EvidenceReader.read(example.script, end.toString(), Source.LIVE, end)
        policy.observe(ShadowSegment(session, start, end, Speaker.REMOTE, final = true,
            context = if (example == Example.TRANSFER) SpeechContext.DIRECT else SpeechContext.NEGATED, evidence))
    }

    fun revoke() {
        permit = null
        policy.tick(false)
    }

    fun keep() {
        policy.keep()
        call.local.keep()
    }

    fun stop() {
        policy.cancel()
        call.local.withdraw()
    }

    fun close() {
        policy.cancel()
        call.local.end()
    }
}
