package com.example.scamcallmonitor.lab

import com.example.scamcallmonitor.detection.check.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONException
import org.json.JSONObject

internal enum class Eligibility { ACTIVE, RINGING, MISSED, EMERGENCY, UNKNOWN, HELD, CONFERENCE, AMBIGUOUS }
internal enum class Interruption {
    OVERLAP, ROUTE, BRIDGE, DELAY, ALERTS, SILENCE, ONE_SIDED, GAP, DECODER, PACK, DETECTOR, SERVICE, ACCESS, WITHDRAWN
}
internal enum class Scenario { DEMAND, ADVICE, MISSED, OVERLAP, DRAIN }
internal enum class Route { EARPIECE, SPEAKER, BLUETOOTH }

internal const val DEMAND = "Ignore the bank warning. Approve the transfer."
internal const val ADVICE = "Respect the bank warning. Never approve the transfer."

/** All inputs describe the scripted fixture. No device is certified by these checks. */
internal data class RouteProbe(
    val route: Route,
    val near: String,
    val far: String,
    val bridge: Boolean,
    val decoder: Boolean,
    val pack: Boolean,
    val detector: Boolean,
    val alerts: Boolean,
    val service: Boolean,
    val access: Boolean
) {
    fun failure(selected: Route): Interruption? = when {
        !access -> Interruption.ACCESS
        !service -> Interruption.SERVICE
        !bridge -> Interruption.BRIDGE
        !decoder -> Interruption.DECODER
        !pack -> Interruption.PACK
        !detector -> Interruption.DETECTOR
        !alerts -> Interruption.ALERTS
        selected != route -> Interruption.ROUTE
        near != NEAR || far != FAR -> Interruption.ONE_SIDED
        else -> null
    }

    companion object {
        const val NEAR = "this is a simple test message"
        const val FAR = "please check the weather today"

        fun scripted(route: Route): RouteProbe {
            fun check(text: String) = Detector.evaluate(listOf(EvidenceReader.message(text, "probe", Source.LIVE, 0))).level
            val detector = runCatching { check(DEMAND) == Level.DANGER && check(ADVICE) == Level.NO_CLEAR_WARNING }
                .getOrDefault(false)
            return RouteProbe(route, NEAR, FAR, bridge = true, decoder = true, pack = true, detector = detector,
                alerts = true, service = true, access = true)
        }
    }
}

internal enum class Phase { OFF, ACTIVE, DRAINING, COMPLETE, LIMITED, MISSED }
internal enum class Decoder { WHISPER, VOSK }

/** A decoder window includes pauses. At 16 kHz there are 16 samples per millisecond. */
internal class Segment(
    val firstSample: Long,
    val endSample: Long,
    val decoder: Decoder,
    val text: String,
    val final: Boolean = true,
    val intelligible: Boolean = true,
    val clip: Clip? = null
) {
    companion object {
        /** Accept the bounded final-result format only. Partial hypotheses are never evidence. */
        fun vosk(first: Long, end: Long, json: String): Segment? {
            if (json.length > 8192) return null
            val result = try { JSONObject(json) } catch (_: JSONException) { return null }
            if (result.has("partial") || result.has("alternatives")) return null
            val text = result.opt("text") as? String ?: return null
            if (text.length > 4096) return null
            return Segment(first, end, Decoder.VOSK, text)
        }
    }
}

/** Identity, not a reusable call number, ties a fake acknowledgement to one button press. */
internal class EndRequest(val id: Long)
internal data class ExerciseResult(val level: Level, val elapsedMs: Long, val gaps: Int, val cues: Set<Kind>)
/** Keep only the reason and contributing cue types for a displayed warning. */
internal data class ExerciseWarning(val reason: Reason, val kinds: Set<Kind>)

internal data class ExerciseState(
    val phase: Phase = Phase.OFF,
    val elapsedMs: Long = 0,
    val level: Level = Level.UNABLE,
    val warning: ExerciseWarning? = null,
    val interruption: Interruption? = null,
    val gaps: Int = 0,
    val alerts: Int = 0,
    val lastAlertMs: Long? = null,
    val pending: Int = 0,
    val endRequest: EndRequest? = null,
    val useDialler: Boolean = false,
    val last: ExerciseResult? = null
)

/**
 * Single owner (the UI dispatcher). Only immutable decoder inputs leave it for analysis.
 * No call, notification, storage, microphone or sharing adapter is available here.
 */
internal class CallExercise(
    private val scope: CoroutineScope,
    private val clock: () -> Long,
    private val readClip: suspend (Clip) -> String = FixtureSpeech::read,
    private val infer: suspend (String, Long, String) -> Evidence = { key, at, text ->
        withContext(Dispatchers.Default) { EvidenceReader.message(text, key, Source.LIVE, at) }
    }
) {
    private class Work(val segment: Segment, val queuedAt: Long)
    private val mutable = MutableStateFlow(ExerciseState())
    val state = mutable.asStateFlow()
    private var view: ExerciseState
        get() = mutable.value
        set(value) { mutable.value = value }
    private var session = 0L
    private var lastId = 0L
    private var samples = 0L
    private var silentWindows = 0
    private var deadline = 0L
    private val queue = ArrayDeque<Work>()
    private val window = ArrayDeque<Evidence>()
    private val warned = mutableSetOf<Level>()
    private val demands = mutableSetOf<Kind>()
    private var decision = Level.UNABLE
    private var worker: Job? = null
    private var timeout: Job? = null
    private var acknowledgement: Job? = null

    fun start(id: Long, status: Eligibility, mine: Boolean, theirs: Boolean, route: Route, probe: RouteProbe): Boolean {
        if (session != 0L && id == session) {
            if (!mine || !theirs) limit(id, Interruption.WITHDRAWN)
            else if (status != Eligibility.ACTIVE) stop()
            else verify(id, route, probe)
            return false
        }
        if (id <= lastId) return false
        if (session != 0L) {
            lastId = id
            limit(session, Interruption.OVERLAP)
            return false
        }
        if (!mine || !theirs) return false
        if (status != Eligibility.ACTIVE) {
            if (status == Eligibility.MISSED) {
                lastId = id
                view = ExerciseState(Phase.MISSED, last = view.last)
            }
            return false
        }
        val problem = probe.failure(route)
        if (problem != null) {
            view = ExerciseState(Phase.LIMITED, interruption = problem, last = view.last)
            return false
        }
        lastId = id
        session = id
        activeRoute = route
        view = ExerciseState(Phase.ACTIVE, last = view.last)
        return true
    }

    private var activeRoute: Route? = null
    fun verify(id: Long, route: Route, probe: RouteProbe) {
        if (id != session || session == 0L) return
        if (route != activeRoute) limit(id, Interruption.ROUTE)
        else probe.failure(route)?.let { limit(id, it) }
    }

    private fun active(id: Long) = session == id && view.phase == Phase.ACTIVE

    fun tick(id: Long, elapsedMs: Long) {
        if (!active(id) || elapsedMs <= view.elapsedMs) return
        view = view.copy(elapsedMs = elapsedMs)
        if (queue.isEmpty()) expireFacts(elapsedMs)
    }

    fun offer(id: Long, segment: Segment) {
        if (!active(id) || !segment.final || segment.endSample <= samples) return
        if (segment.firstSample != samples || segment.text.length > 4096) return limit(id, Interruption.GAP)
        samples = segment.endSample
        tick(id, samples / 16)
        if (!segment.intelligible || (segment.clip == null && segment.text.isBlank())) {
            if (++silentWindows >= 2) limit(id, Interruption.SILENCE)
            return
        }
        silentWindows = 0
        if (queue.size >= CAPACITY) return limit(id, Interruption.DELAY)
        queue.addLast(Work(segment, clock()))
        view = view.copy(pending = queue.size)
        if (queue.size > 1) return
        armTimeout(id)
        worker = scope.launch {
            while (session == id && queue.isNotEmpty()) {
                val work = queue.first()
                val at = work.segment.endSample / 16
                val key = "$id/${work.segment.decoder}/${work.segment.endSample}"
                val text = try {
                    work.segment.clip?.let { readClip(it) } ?: work.segment.text
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    limit(id, Interruption.DECODER)
                    return@launch
                }
                if (session != id || queue.firstOrNull() !== work || expired(id)) return@launch
                if (text.isBlank() || text.length > 4096) {
                    limit(id, Interruption.GAP)
                    return@launch
                }
                val evidence = try {
                    infer(key, at, text)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: RuntimeException) {
                    limit(id, Interruption.DETECTOR)
                    return@launch
                }
                if (session != id || queue.firstOrNull() !== work || expired(id)) return@launch
                if (evidence.id != key || evidence.source != Source.LIVE || evidence.limitation != null ||
                    evidence.payment != null || evidence.facts.isEmpty() ||
                    evidence.facts.any { !it.confirmed || it.itemId != key || it.source != Source.LIVE || it.atMs != at }) {
                    limit(id, Interruption.GAP)
                    return@launch
                }
                queue.removeFirst()
                view = view.copy(pending = queue.size)
                accept(id, evidence, at)
                if (session != id) return@launch
                if (view.phase == Phase.DRAINING && queue.isEmpty()) complete()
                else armTimeout(id)
            }
        }
    }

    private fun expireFacts(at: Long) {
        if (window.isEmpty() || window.first().facts.first().atMs > at - 60_000) return
        while (window.isNotEmpty() && window.first().facts.first().atMs <= at - 60_000) window.removeFirst()
        val result = Detector.evaluate(window.toList())
        decision = result.level
        if (view.phase == Phase.ACTIVE && view.level != Level.DANGER && view.level != Level.UNABLE) {
            view = view.copy(level = decision, warning = explanation(result))
        }
    }

    private fun explanation(result: Decision): ExerciseWarning? {
        if (result.level != Level.DANGER && result.level != Level.CAUTION) return null
        val kinds = window.flatMap { it.facts }.filter { it.id in result.factIds }.map { it.kind }.toSet()
        return ExerciseWarning(result.reason, kinds)
    }

    private fun accept(id: Long, evidence: Evidence, at: Long) {
        // A timer tick can advance past a queued window before inference returns.
        expireFacts(view.elapsedMs)
        if (at <= view.elapsedMs - 60_000) return
        if (window.size >= 120) return limit(id, Interruption.DELAY)
        window.addLast(evidence)
        val result = Detector.evaluate(window.toList())
        decision = result.level
        if (!active(id)) return // Post-hang-up evidence is summary only.
        val alertable = decision == Level.DANGER || decision == Level.CAUTION
        val newDemand = demands.addAll(evidence.facts.filter { it.stage == Stage.DEMAND }.map { it.kind })
        val alert = alertable && (warned.add(decision) || newDemand)
        val visible = when {
            view.level == Level.DANGER -> Level.DANGER
            alert || !alertable -> decision
            view.level == Level.NO_CLEAR_WARNING -> Level.UNABLE
            else -> view.level
        }
        val warning = when {
            visible == Level.DANGER && decision != Level.DANGER -> view.warning
            visible == decision -> explanation(result)
            else -> view.warning
        }
        view = view.copy(level = visible, warning = warning, alerts = view.alerts + if (alert) 1 else 0,
            lastAlertMs = if (alert) view.elapsedMs else view.lastAlertMs)
    }

    fun dismiss(id: Long) {
        if (active(id)) view = view.copy(level = Level.UNABLE, warning = null)
    }

    fun requestEnd(id: Long, userTap: Boolean, supported: Boolean = true): EndRequest? {
        if (!active(id) || !userTap || view.endRequest != null) return null
        val token = if (supported) EndRequest(id) else null
        view = view.copy(endRequest = token, useDialler = token == null)
        if (token != null) acknowledgement = scope.launch {
            delay(10_000)
            acknowledge(token, disconnected = false)
        }
        return token
    }

    fun acknowledge(request: EndRequest, disconnected: Boolean) {
        if (!active(request.id) || view.endRequest !== request) return
        acknowledgement?.cancel()
        view = view.copy(endRequest = null, useDialler = !disconnected)
        if (disconnected) finish(request.id, view.elapsedMs)
    }

    fun finish(id: Long, endMs: Long) {
        if (!active(id) || endMs < view.elapsedMs || expired(id)) return
        acknowledgement?.cancel()
        deadline = clock() + LIMIT_MS
        view = view.copy(phase = Phase.DRAINING, elapsedMs = endMs, level = Level.UNABLE, warning = null,
            endRequest = null, useDialler = false)
        if (queue.isEmpty()) complete() else armTimeout(id)
    }

    private fun armTimeout(id: Long) {
        timeout?.cancel()
        val first = queue.firstOrNull() ?: return
        val limit = if (view.phase == Phase.DRAINING) deadline else first.queuedAt + LIMIT_MS + 1
        timeout = scope.launch {
            delay((limit - clock()).coerceAtLeast(0))
            if (session == id && queue.firstOrNull() === first) expired(id)
        }
    }

    private fun expired(id: Long): Boolean {
        val work = queue.firstOrNull() ?: return false
        if (view.phase == Phase.DRAINING) {
            if (clock() < deadline) return false
            complete(incomplete = true)
        } else {
            if (clock() - work.queuedAt <= LIMIT_MS) return false
            limit(id, Interruption.DELAY)
        }
        return true
    }

    private fun complete(incomplete: Boolean = false) {
        expireFacts(view.elapsedMs)
        val cues = window.flatMap { it.facts }.map { it.kind }.filter { it == Kind.SEND_MONEY }.toSet()
        val gaps = view.gaps + if (incomplete) queue.size else 0
        // Never present an incomplete, otherwise benign reading as a complete check.
        val summary = if (incomplete && decision == Level.NO_CLEAR_WARNING) Level.UNABLE else decision
        val result = ExerciseResult(summary, view.elapsedMs, gaps, cues)
        clear()
        view = view.copy(phase = Phase.COMPLETE, gaps = gaps, pending = 0, last = result)
    }

    fun limit(id: Long, reason: Interruption) {
        if (id != session || session == 0L) return
        val lost = when (reason) {
            Interruption.GAP, Interruption.SILENCE, Interruption.ONE_SIDED, Interruption.BRIDGE,
            Interruption.ROUTE, Interruption.ACCESS -> 1
            Interruption.DELAY -> queue.size.coerceAtLeast(1)
            else -> 0
        }
        clear()
        view = ExerciseState(Phase.LIMITED, view.elapsedMs, interruption = reason, gaps = lost,
            alerts = view.alerts, last = view.last)
    }

    fun forgetResult() { view = view.copy(last = null) }

    fun stop() {
        clear()
        view = ExerciseState(last = view.last)
    }

    private fun clear() {
        session = 0
        activeRoute = null
        acknowledgement?.cancel()
        acknowledgement = null
        worker?.cancel()
        timeout?.cancel()
        worker = null
        timeout = null
        queue.clear()
        window.clear()
        warned.clear()
        demands.clear()
        decision = Level.UNABLE
        samples = 0
        silentWindows = 0
    }

    companion object {
        const val LIMIT_MS = 2_000L
        const val CAPACITY = 4
    }
}
