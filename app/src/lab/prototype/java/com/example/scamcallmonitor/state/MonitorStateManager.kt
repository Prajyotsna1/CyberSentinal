/*
 * ScamCallMonitor: Live Cellular Call Audio Capture & STT Prototype
 */

package com.example.scamcallmonitor.state

import android.content.Context
import com.example.scamcallmonitor.history.ScamHistoryRepository
import com.example.scamcallmonitor.history.ScamIncident
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

object MonitorStateManager {
    private val _state = MutableStateFlow(UiMonitorState())
    val state = _state.asStateFlow()

    private val timeFormatter = java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss")
    private var hasAlertedForCurrentCall = false

    fun updateShizukuStatus(available: Boolean, granted: Boolean) {
        _state.update {
            it.copy(
                isShizukuAvailable = available,
                isShizukuPermissionGranted = granted
            )
        }
    }

    fun updateCallStatus(active: Boolean, number: String = "", context: Context? = null) {
        val now = System.currentTimeMillis()
        if (_state.value.isSimulation) clearTranscripts()
        if (active) {
            // Called on RINGING and again on ACTIVE; only a genuinely new call resets per-call state.
            val isNewCall = !_state.value.isCallActive
            if (isNewCall) hasAlertedForCurrentCall = false
            _state.update {
                val base = if (!isNewCall) it else it.copy(
                    partialTranscript = "",
                    transcriptHistory = emptyList(),
                    isScamDetected = false,
                    scamScore = 0,
                    scamTactic = "",
                    scamExplanation = "",
                    scamReasons = emptyList(),
                    timeline = emptyList(),
                    urgencyLevel = "LOW",
                    offlineScore = 0
                )
                base.copy(
                    isCallActive = true,
                    callNumber = number,
                    callStartTimeMs = now,
                    callDurationFormatted = "00:01",
                    statusMessage = "Call Active ($number)"
                )
            }
        } else {
            hasAlertedForCurrentCall = false
            try {
                com.example.scamcallmonitor.alerts.ScamAlertNotificationManager.dismissAlert(
                    context ?: com.example.scamcallmonitor.ScamCallApplication.instance
                )
            } catch (_: Exception) {}

            val current = _state.value
            val durationMs = if (current.callStartTimeMs > 0) now - current.callStartTimeMs else 0L
            val minutes = (durationMs / 1000) / 60
            val seconds = (durationMs / 1000) % 60
            val durationStr = if (minutes > 0) "${minutes}m ${seconds}s" else "${seconds}s"

            if (context != null && !current.isSimulation && current.isScamDetected) {
                val incident = ScamIncident(
                    dateTimeFormatted = ScamHistoryRepository.formatCurrentDateTime(),
                    phoneNumber = current.callNumber.ifBlank { "Unknown Incoming" },
                    durationFormatted = durationStr,
                    scamType = current.scamTactic.ifBlank { "Fraudulent Phishing Call" },
                    scamScore = current.scamScore,
                    urgencyLevel = current.urgencyLevel,
                    explanation = current.scamExplanation.ifBlank { "Caller utilized high-pressure deception tactics to elicit sensitive information." },
                    tacticsUsed = current.scamReasons,
                    timeline = current.timeline,
                    // The lines that show why the call was flagged, not whatever was said last.
                    transcriptSnippet = com.example.scamcallmonitor.detection.EvidenceSnippet.build(
                        current.transcriptHistory.filter { it.speaker == Speaker.CALLER }.map { it.text },
                        com.example.scamcallmonitor.detection.ScamClassifierHolder.classifier
                    )
                )
                ScamHistoryRepository.save(context, incident)
            }

            _state.update {
                it.copy(
                    isCallActive = false,
                    isSimulation = false,
                    simulationScenarioName = null,
                    statusMessage = "Call Ended ($durationStr)"
                )
            }
        }
    }

    fun updateStreamStatus(connected: Boolean, codec: String = "") {
        _state.update {
            it.copy(
                isStreamConnected = connected,
                activeCodec = if (codec.isNotEmpty()) codec else it.activeCodec,
                statusMessage = if (connected) "Audio Stream Active ($codec)" else "Audio Stream Disconnected"
            )
        }
    }

    // Packet telemetry arrives ~50x/second. Publishing each one recomposes the whole Live screen
    // (including the transcript), so counters are accumulated and published at most 4x/second.
    private val pendingPacketCount = java.util.concurrent.atomic.AtomicLong(0)
    private val pendingPacketBytes = java.util.concurrent.atomic.AtomicLong(0)
    @Volatile private var lastPacketPublishMs = 0L
    private const val PACKET_PUBLISH_INTERVAL_MS = 250L

    fun onPacketReceived(packet: PacketInfo) {
        pendingPacketCount.incrementAndGet()
        pendingPacketBytes.addAndGet(packet.sizeBytes.toLong())
        val now = System.currentTimeMillis()
        if (now - lastPacketPublishMs < PACKET_PUBLISH_INTERVAL_MS) return
        lastPacketPublishMs = now

        val count = pendingPacketCount.getAndSet(0)
        val bytes = pendingPacketBytes.getAndSet(0)
        _state.update {
            it.copy(
                totalPacketsReceived = it.totalPacketsReceived + count,
                totalBytesReceived = it.totalBytesReceived + bytes,
                lastPacket = packet
            )
        }
    }

    fun setTranscribing(active: Boolean) {
        if (_state.value.isTranscribing != active) _state.update { it.copy(isTranscribing = active) }
    }

    fun updateSttModelStatus(
        isReady: Boolean,
        status: String,
        progress: Int = 0,
        isDownloading: Boolean = false
    ) {
        _state.update {
            it.copy(
                isSttModelReady = isReady,
                sttStatusMessage = status,
                sttDownloadProgress = progress,
                isDownloadingModel = isDownloading
            )
        }
    }

    fun updatePartialTranscript(partial: String) {
        _state.update {
            it.copy(partialTranscript = partial)
        }
        // Re-score on streaming partials (Vosk) so an alert can fire before the sentence ends.
        if (partial.isNotBlank()) runOfflineScorer(partial)
    }

    fun addFinalTranscript(
        text: String,
        speaker: Speaker = Speaker.CALLER,
        timeMs: Long = System.currentTimeMillis()
    ) {
        // Our own spoken warning, captured by the call recording, is not the caller speaking.
        if (com.example.scamcallmonitor.alerts.OwnWarningFilter.matches(text)) {
            return
        }
        val timestamp = runCatching {
            val localTime = java.time.Instant.ofEpochMilli(timeMs)
                .atZone(java.time.ZoneId.systemDefault())
                .toLocalTime()
            localTime.format(timeFormatter)
        }.getOrDefault("Live")

        val entry = TranscriptEntry(
            speaker = speaker,
            text = text,
            timeMs = timeMs,
            timestampFormatted = timestamp
        )
        _state.update { current ->
            current.copy(
                partialTranscript = "",
                transcriptHistory = current.transcriptHistory + entry
            )
        }
        runOfflineScorer()
    }

    /**
     * Scores the caller's speech on-device, with no network:
     *  - Our trained classifier (assets/scam_model.json) on the last 3 sentences: probability -> risk score,
     *    category -> explanation.
     *  - Keyword rules over the whole call with conversation context (ConversationContextAnalyzer):
     *    red-flag chips; when a model is loaded they go red only when very sure.
     * Without a bundled model, the keyword rules alone decide (previous behaviour).
     * Gemini, when enabled, is merged in separately via updateScamEvaluation (max score wins).
     *
     * @param partial in-progress (not yet final) words from a streaming STT engine such as Vosk.
     */
    private fun runOfflineScorer(partial: String = "") {
        val recentCaller = _state.value.transcriptHistory.filter { it.speaker == Speaker.CALLER }
        updateTimeline(recentCaller)
        // Same function the evaluation harness measures (app/src/test/.../evaluation).
        val verdict = com.example.scamcallmonitor.detection.LiveCallScorer.score(
            callerLines = recentCaller.map { it.text },
            partial = partial,
            classifier = com.example.scamcallmonitor.detection.ScamClassifierHolder.classifier
        ) ?: return

        val log = com.example.scamcallmonitor.utils.AppLogger
        val context = verdict.context
        if (context.contextLift > 0) {
            log.i(
                "CONTEXT",
                "Whole-call score ${context.result.score} vs best single sentence ${context.bestIsolatedScore} " +
                    "(${context.sentenceCount} sentences, linked=${context.linkedFollowUps.size}, " +
                    "script=${context.followsScamScript}, asks=${context.askCount})"
            )
        }
        verdict.model?.let { m ->
            log.d(
                "SCAM_CLASSIFIER",
                "label=${m.label} p=${"%.2f".format(m.confidence)} risk=${m.riskScore} " +
                    "rules=${context.result.score} -> ${verdict.score} (${verdict.source}) in ${m.inferenceMicros}us"
            )
        }

        _state.update { it.copy(offlineScore = verdict.score) }
        if (verdict.score < com.example.scamcallmonitor.detection.LiveCallScorer.SHOW_FLOOR) return
        updateScamEvaluation(
            isScam = verdict.isScam,
            score = verdict.score,
            tactic = verdict.tactic,
            reasons = verdict.reasons,
            explanation = verdict.explanation,
            urgency = verdict.urgency
        )
    }

    /** Rebuilds the scam timeline from the caller's finished sentences (not the in-progress partial). */
    private fun updateTimeline(callerLines: List<TranscriptEntry>) {
        if (callerLines.isEmpty()) return
        val start = _state.value.callStartTimeMs
            .takeIf { it > 0 && it <= callerLines.first().timeMs } ?: callerLines.first().timeMs
        val timeline = com.example.scamcallmonitor.detection.ScamTimeline.build(
            callerLines.map { (it.timeMs - start) to it.text }
        )
        if (timeline != _state.value.timeline) _state.update { it.copy(timeline = timeline) }
    }

    fun updateGeminiStatus(enabled: Boolean) {
        _state.update {
            it.copy(isGeminiEnabled = enabled)
        }
    }

    /** Warning-sign chips shown on Home; more than this is noise, not information. */
    private const val MAX_WARNING_SIGNS = 5
    private val NON_ANSWERS = setOf("none", "n/a", "na", "unknown", "not a scam", "no scam", "not applicable")

    private fun isMeaningful(text: String): Boolean =
        text.isNotBlank() && text.trim().trimEnd('.').lowercase() !in NON_ANSWERS

    fun updateScamEvaluation(
        isScam: Boolean,
        score: Int,
        tactic: String = "",
        reasons: List<String>,
        explanation: String = "",
        urgency: String
    ) {
        _state.update { current ->
            // Only an evaluation that actually says "scam" may describe the scam. A later silent or
            // harmless chunk (e.g. Gemini: is_scam=false, tactic "None") must not overwrite the
            // tactic and explanation of the scam already found on this call.
            val saysScam = isScam || score >= 50
            val takeText = saysScam && (score >= current.scamScore || current.scamTactic.isBlank())
            val newSigns = if (saysScam) reasons.filter { isMeaningful(it) } else emptyList()
            val mergedReasons = (current.scamReasons + newSigns).distinct().take(MAX_WARNING_SIGNS)
            val newScore = maxOf(score, current.scamScore)
            val newUrgency = if (urgency.equals("HIGH", ignoreCase = true) || current.urgencyLevel.equals("HIGH", ignoreCase = true)) {
                "HIGH"
            } else if (urgency.equals("MEDIUM", ignoreCase = true) || current.urgencyLevel.equals("MEDIUM", ignoreCase = true)) {
                "MEDIUM"
            } else {
                "LOW"
            }

            val updated = current.copy(
                isScamDetected = isScam || current.isScamDetected || newScore >= 50,
                scamScore = newScore,
                scamTactic = if (takeText && isMeaningful(tactic)) tactic else current.scamTactic,
                scamExplanation = if (takeText && isMeaningful(tactic) && explanation.isNotBlank()) explanation else current.scamExplanation,
                scamReasons = mergedReasons,
                urgencyLevel = newUrgency
            )

            if (!updated.isSimulation && (updated.isScamDetected || newScore >= 50) && !hasAlertedForCurrentCall) {
                hasAlertedForCurrentCall = true
                try {
                    val appCtx = com.example.scamcallmonitor.ScamCallApplication.instance
                    com.example.scamcallmonitor.alerts.ScamAlertNotificationManager.triggerScamAlert(
                        context = appCtx,
                        scamScore = newScore,
                        tactic = updated.scamTactic,
                        explanation = updated.scamExplanation,
                        phoneNumber = updated.callNumber
                    )
                } catch (e: Exception) {
                    com.example.scamcallmonitor.utils.AppLogger.e("SCAM_ALERT", "Failed to trigger emergency scam alert: ${e.message}")
                }
            }

            updated
        }
    }

    fun clearTranscripts() {
        // Clearing ends the current (real or demo) session: the next scam must alert again.
        hasAlertedForCurrentCall = false
        com.example.scamcallmonitor.utils.AppLogger.i("VOSK_STT", "Transcripts cleared by user")
        _state.update {
            it.copy(
                partialTranscript = "",
                transcriptHistory = emptyList(),
                isSimulation = false,
                simulationScenarioName = null,
                isCallActive = false,
                callNumber = "",
                isScamDetected = false,
                scamScore = 0,
                scamTactic = "",
                scamExplanation = "",
                scamReasons = emptyList(),
                timeline = emptyList(),
                urgencyLevel = "LOW",
                offlineScore = 0,
                callDurationFormatted = "00:00"
            )
        }
    }

    fun resetStats() {
        pendingPacketCount.set(0)
        pendingPacketBytes.set(0)
        _state.update {
            it.copy(
                totalPacketsReceived = 0,
                totalBytesReceived = 0,
                lastPacket = null,
                isStreamConnected = false,
                partialTranscript = ""
            )
        }
    }
}
