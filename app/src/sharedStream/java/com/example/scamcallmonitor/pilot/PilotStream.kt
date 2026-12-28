package com.example.scamcallmonitor.pilot

import com.example.scamcallmonitor.detection.check.*
import kotlinx.coroutines.*

internal enum class Loss { DECLINED, WITHDRAWN, ROUTE, INELIGIBLE, ALERTS, MODEL, ONE_SIDE, GAP, SILENCE, DELAY, LANGUAGE, INCOMPLETE }

internal class IncompleteSpeech : Exception()

internal data class Warning(val level: Level, val reason: Reason, val demands: Set<Kind>, val bypassWarning: Boolean)

/** Ownership of both mono 16 kHz buffers transfers to receive(), even on rejection.
 * The decoder may only consume the remote channel. Partial text never reaches the detector. */
internal class AudioPair(
    val first: Long, val local: ShortArray, val remote: ShortArray,
    val decode: suspend (ShortArray) -> Speech? = { null }
) {
    val end = first + remote.size
    fun erase() {
        local.fill(0)
        remote.fill(0)
    }
}

internal class Speech(val first: Long, val end: Long, val text: String, val final: Boolean, val endpoint: Boolean = true)

/** No provider or call-control handle is available to the analysis worker. */
internal class PilotStream(
    private val scope: CoroutineScope,
    private val now: () -> Long,
    private val fail: (Loss) -> Unit,
    private val verifiedQuiet: () -> Boolean = { false },
    private val onFinal: (Speech, Evidence, Long) -> Unit = { _, _, _ -> },
    private val publish: (Warning?, Int, Int) -> Unit
) {
    private class Work(val frame: AudioPair, val deadline: Long)
    private val queue = ArrayDeque<Work>()
    private class Reading(val data: Evidence, val expires: Long)
    private val window = ArrayDeque<Reading>()
    private var visibleFacts = emptySet<String>()
    private var worker: Job? = null
    private var timeout: Job? = null
    private var next = 0L
    private var finalEnd = 0L
    val processedSpeech get() = !closed && finalEnd > 0L
    var lastVoiceMs = 0L
        private set
    private var lastLocal = 0L
    private var lastRemote = 0L
    private var alerts = 0
    private var visible: Warning? = null
    private var closed = false

    fun offer(frame: AudioPair) {
        val rejection = when {
            frame.local === frame.remote || frame.local.size != frame.remote.size -> Loss.ONE_SIDE
            frame.first != next || frame.remote.isEmpty() -> Loss.GAP
            queue.size >= 100 || frame.end - (queue.firstOrNull()?.frame?.first ?: next) > 32_000 -> Loss.DELAY
            else -> null
        }
        if (rejection != null || closed) {
            frame.erase()
            if (!closed) fail(requireNotNull(rejection))
            return
        }
        next = frame.end
        queue.addLast(Work(frame, now() + 2_000))
        publish(visible, alerts, queue.size)
        if (queue.size > 1) return
        worker = scope.launch {
            while (!closed && queue.isNotEmpty()) {
                val work = queue.first()
                if (now() >= work.deadline) return@launch fail(Loss.DELAY)
                timeout = scope.launch {
                    delay((work.deadline - now()).coerceAtLeast(0))
                    if (!closed && queue.firstOrNull() === work) fail(Loss.DELAY)
                }
                try {
                    process(work)
                } catch (e: CancellationException) {
                    if (!closed) fail(Loss.MODEL)
                    throw e
                } catch (_: IncompleteSpeech) {
                    if (!closed) fail(Loss.INCOMPLETE)
                } catch (_: Exception) {
                    if (!closed) fail(Loss.MODEL)
                } finally {
                    work.frame.erase()
                    timeout?.cancel()
                }
                if (closed) return@launch
                queue.removeFirst()
                publish(visible, alerts, queue.size)
            }
        }
    }

    private suspend fun process(work: Work) {
        val frame = work.frame
        // Amplitude is a fixture health check only. Quiet audio never establishes safety.
        val (local, remote, segment) = withContext(Dispatchers.Default) {
            Triple(frame.local.any { kotlin.math.abs(it.toInt()) > 128 },
                frame.remote.any { kotlin.math.abs(it.toInt()) > 128 }, frame.decode(frame.remote))
        }
        if (closed) return
        if (now() >= work.deadline) return fail(Loss.DELAY)
        if (local) lastLocal = frame.end
        if (remote) {
            lastRemote = frame.end
            lastVoiceMs = work.deadline - 2_000
        }
        // A verified pair of live tracks can remain quiet during a 10-second warning.
        // This never relaxes the frame, skew, queue or decode deadlines.
        val quiet = frame.end - maxOf(lastLocal, lastRemote)
        val oneSide = frame.end - minOf(lastLocal, lastRemote)
        if (quiet >= 80_000 || oneSide >= 160_000) {
            if (quiet >= 320_000 || oneSide >= 480_000 || !verifiedQuiet())
                return fail(if (quiet >= 80_000) Loss.SILENCE else Loss.ONE_SIDE)
        }
        expire(frame.end / 16)
        if (segment == null || !segment.final || segment.end <= finalEnd) return
        if (segment.first < 0 || segment.first >= segment.end || segment.end > frame.end ||
            frame.end - segment.end > 32_000 || lastRemote <= segment.first) return fail(Loss.GAP)
        if (segment.first < finalEnd) return // Overlapping revisions cannot count twice.
        if (segment.text.isBlank() || segment.text.length > 4096) return fail(Loss.MODEL)
        val at = segment.end / 16
        val evidence = withContext(Dispatchers.Default) {
            EvidenceReader.message(segment.text, segment.end.toString(), Source.LIVE, at)
        }
        if (closed) return
        if (now() >= work.deadline) return fail(Loss.DELAY)
        if (evidence.limitation != null || evidence.facts.isEmpty()) return fail(Loss.MODEL)
        finalEnd = segment.end
        if (window.size >= 120) return fail(Loss.DELAY)
        val old = Detector.evaluate(window.map { it.data }).level
        val previous = demands()
        window.addLast(Reading(evidence, work.deadline - 2_000 + 60_000))
        onFinal(segment, evidence, work.deadline - 2_000 - (frame.end - segment.end) / 16)
        if (closed) return
        val result = Detector.evaluate(window.map { it.data })
        if (result.level != Level.CAUTION && result.level != Level.DANGER) return
        val distinct = demands() - previous
        if (result.level > old || distinct.isNotEmpty()) {
            alerts++
            // A segment can contain multiple pressure cues. The detector returns only
            // one corroborating fact, so also check the contributing segment itself.
            val facts = window.flatMap { it.data.facts }.filter { it.confirmed }
            visibleFacts = facts.filter { it.id in result.factIds || it.kind in distinct }.map { it.itemId }.toSet()
            visible = Warning(result.level, result.reason, distinct.ifEmpty { demands() },
                facts.any { it.itemId in visibleFacts && it.kind == Kind.BYPASS_WARNING })
        }
    }

    private fun demands() = window.flatMap { it.data.facts }.filter { it.stage == Stage.DEMAND }.map { it.kind }.toSet()

    // Sample time stops between examples. Monotonic time still expires the evidence.
    fun tick() {
        expire(next / 16)
        publish(visible, alerts, queue.size)
    }

    private fun expire(at: Long) {
        val current = now()
        while (window.isNotEmpty()) {
            val oldest = window.first()
            if (oldest.expires > current && oldest.data.facts.first().atMs > at - 60_000) break
            if (window.removeFirst().data.id in visibleFacts) {
                visible = null
                visibleFacts = emptySet()
            }
        }
    }

    fun dismiss() {
        visibleFacts = emptySet()
        visible = null
        publish(null, alerts, queue.size)
    }

    fun close() {
        closed = true
        lastVoiceMs = 0L
        worker?.cancel()
        timeout?.cancel()
        queue.forEach { it.frame.erase() }
        queue.clear()
        window.clear()
        visibleFacts = emptySet()
        visible = null
    }
}
