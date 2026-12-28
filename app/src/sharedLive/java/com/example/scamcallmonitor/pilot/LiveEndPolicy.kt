package com.example.scamcallmonitor.pilot

import com.example.scamcallmonitor.detection.check.*
import com.example.scamcallmonitor.media.CtcReading

internal enum class TrialMode { SHADOW, DISCONNECT }

internal enum class EndStage {
    OFF, GUIDE, ENABLED, ARMED, WAITING, COUNTING, RECHECK, SUBMITTED,
    KEPT, CANCELLED, WOULD_END, UNCONFIRMED, CONFIRMED
}

internal enum class DisarmReason { STOP, CHECKS, AUDIO, SPEECH, CONTEXT, TIMING, DISPLAY, PEER, EVIDENCE }
internal data class EndView(val stage: EndStage = EndStage.OFF, val seconds: Int = 0,
                            val reason: DisarmReason? = null) {
    val counting get() = stage in setOf(EndStage.WAITING, EndStage.COUNTING, EndStage.RECHECK)
}

/** One instance per call, serialized by the service on main. Never stores text or a call handle. */
internal class LiveEndPolicy {
    var view = EndView()
        private set
    var firstEvidence: Long? = null
        private set
    var lastFinal = 0L
        private set
    private val window = ArrayDeque<Evidence>()
    private var expires = Long.MAX_VALUE
    private var deadline = 0L
    private var lastVisible = 0L
    private var peerReady = false
    private val stage get() = view.stage
    val monitoring get() = stage == EndStage.ARMED || view.counting

    fun guide() { if (stage == EndStage.OFF) view = EndView(EndStage.GUIDE) }
    fun enable() { if (stage == EndStage.GUIDE) view = EndView(EndStage.ENABLED) }
    fun arm(sample: Long) {
        if (stage != EndStage.ENABLED) return
        lastFinal = sample
        view = EndView(EndStage.ARMED)
    }

    fun cancel(keep: Boolean = false, reason: DisarmReason = DisarmReason.STOP) {
        if (monitoring || stage == EndStage.GUIDE || stage == EndStage.ENABLED || (keep && stage == EndStage.OFF))
            finish(if (keep) EndStage.KEPT else EndStage.CANCELLED, if (keep) null else reason)
    }

    fun accept(speech: Speech, evidence: Evidence, captured: Long, now: Long) {
        if (!monitoring) return
        if (stage != EndStage.ARMED || !speech.final || speech.first < lastFinal || speech.first >= speech.end)
            return cancel(reason = DisarmReason.SPEECH)
        if (now - captured !in 0L until 2_000L || now >= expires) return cancel(reason = DisarmReason.TIMING)
        // A silence endpoint can still leave a dangling phrase. Such a reading
        // can warn, but must never contribute to this or a later countdown.
        val text = speech.text.trimEnd()
        if (text.lastOrNull() !in endings || text.endsWith("..") || dangling.containsMatchIn(text))
            return cancel(reason = DisarmReason.SPEECH)
        if (uncertain.containsMatchIn(text) || CtcReading.negative.containsMatchIn(text))
            return cancel(reason = DisarmReason.CONTEXT)
        if (evidence.source != Source.LIVE ||
            evidence.limitation != null || evidence.audioGap || evidence.payment != null ||
            evidence.paymentIssue != null || evidence.facts.isEmpty() || evidence.id.isBlank() ||
            window.size >= 120 || window.any { it.id == evidence.id } || evidence.facts.any {
                !it.confirmed || it.source != Source.LIVE || it.itemId != evidence.id ||
                    it.atMs != speech.end / 16 || it.kind == Kind.PROTECTIVE || it.kind == Kind.DISCLOSURE
            }) return cancel(reason = DisarmReason.EVIDENCE)
        lastFinal = speech.end
        // A reference such as "an email from the bank" does not establish impersonation.
        val facts = evidence.facts.filterNot { fact ->
            if (fact.kind != Kind.CLAIMED_ROLE) return@filterNot false
            val range = fact.range ?: return@filterNot true
            range.isEmpty() || range.first < 0 || range.last >= speech.text.length ||
                speech.text.substring(range).startsWith("from the", ignoreCase = true)
        }
        // Ordinary conversation before a demand need not stay in memory or block a local reply.
        if (facts.any(EndEvidence::relevant)) {
            if (firstEvidence == null) firstEvidence = speech.first
            expires = minOf(expires, captured + 60_000)
            window.addLast(evidence.copy(facts = facts))
        }
        // A stable sentence may have more words following. Wait for a complete utterance.
        if (speech.endpoint && EndEvidence.qualifies(window)) {
            deadline = captured + 5_000
            view = EndView(EndStage.WAITING, 10)
        }
    }

    fun check(now: Long, eligible: Boolean) {
        when {
            !eligible -> cancel(reason = DisarmReason.CHECKS)
            now >= expires -> cancel(reason = DisarmReason.TIMING)
            stage == EndStage.WAITING && now > deadline -> cancel(reason = DisarmReason.DISPLAY)
            stage in listOf(EndStage.COUNTING, EndStage.RECHECK) && now - lastVisible !in 0..500 ->
                cancel(reason = DisarmReason.DISPLAY)
            stage == EndStage.RECHECK && now - deadline > 1_000 -> cancel(reason = DisarmReason.PEER)
        }
    }

    fun acknowledge() { if (stage == EndStage.RECHECK) peerReady = true }

    // Enter RECHECK at expiry. Only a later visible frame after the peer's reply can submit.
    fun frame(now: Long, visible: Boolean, eligible: Boolean, mode: TrialMode) {
        check(now, eligible)
        if (!view.counting) return
        if (!visible) {
            if (stage != EndStage.WAITING) cancel(reason = DisarmReason.DISPLAY)
            return
        }
        lastVisible = now
        if (stage == EndStage.WAITING) deadline = now + 10_000
        when {
            now < deadline -> view = EndView(EndStage.COUNTING, ((deadline - now + 999) / 1000).toInt())
            stage == EndStage.COUNTING -> view = EndView(EndStage.RECHECK)
            now > deadline && peerReady -> finish(when {
                !EndEvidence.qualifies(window) -> EndStage.CANCELLED
                mode == TrialMode.SHADOW -> EndStage.WOULD_END
                else -> EndStage.SUBMITTED
            })
        }
    }

    fun result(confirmed: Boolean) {
        if (stage == EndStage.SUBMITTED) finish(if (confirmed) EndStage.CONFIRMED else EndStage.UNCONFIRMED)
    }

    private fun finish(next: EndStage, reason: DisarmReason? = null) {
        window.clear()
        view = EndView(next, reason = reason)
    }

    private companion object {
        val endings = setOf('.', '!', '।')
        val dangling = Regex("""(?i)(?:^|\s)(and|or|but|unless|because|except|although|if|और|लेकिन|आणि|पण|aur|lekin)[.!।]$""")
        // Extra exclusions for reported speech, doubts and refusals beyond the warning rules.
        val uncertain = Regex(
            """["“”‘’'?]|\b(no|not|never|cannot|refuse|said|says?|told|asked|quoted?|example|advice|scam(mers?)?|maybe|might|if|mat|nahi+n?|nak[oā]|kaha|bola|bol[ae])\b""" +
                """|नहीं|नाही|नको|मत |कहा|बोला|सांगित|म्हण|फसवणूक|उदाहरण|अगर|जर """,
            RegexOption.IGNORE_CASE
        )
    }
}
