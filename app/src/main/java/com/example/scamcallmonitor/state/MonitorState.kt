/*
 * ScamCallMonitor: Live Cellular Call Audio Capture & STT Prototype
 */

package com.example.scamcallmonitor.state

import android.content.Context
import com.example.scamcallmonitor.history.ScamHistoryRepository
import com.example.scamcallmonitor.history.ScamIncident
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class Speaker { CALLER, USER }

data class PacketInfo(
    val sequenceNumber: Long = 0,
    val sizeBytes: Int = 0,
    val pts: Long = 0,
    val codec: String = "",
    val isConfig: Boolean = false,
    val deltaMs: Long = 0,
    val timestampMs: Long = 0
)

data class TranscriptEntry(
    val id: Long = System.currentTimeMillis(),
    val speaker: Speaker = Speaker.CALLER,
    val text: String,
    val timeMs: Long = System.currentTimeMillis(),
    val timestampFormatted: String = ""
)

data class UiMonitorState(
    val isShizukuAvailable: Boolean = false,
    val isShizukuPermissionGranted: Boolean = false,
    val isCallActive: Boolean = false,
    val callNumber: String = "",
    val isStreamConnected: Boolean = false,
    val totalPacketsReceived: Long = 0,
    val totalBytesReceived: Long = 0,
    val lastPacket: PacketInfo? = null,
    val activeCodec: String = "Unknown",
    val statusMessage: String = "Idle",

    // Simulation / Demo State
    val isSimulation: Boolean = false,
    val simulationScenarioName: String? = null,

    // Speech-to-Text State
    val isSttModelReady: Boolean = false,
    val isDownloadingModel: Boolean = false,
    val sttDownloadProgress: Int = 0,
    val sttStatusMessage: String = "Model not downloaded",
    val partialTranscript: String = "",
    val transcriptHistory: List<TranscriptEntry> = emptyList(),

    // Gemini AI & Scam Detection State
    val isGeminiEnabled: Boolean = false,
    val isScamDetected: Boolean = false,
    val scamScore: Int = 0,
    val scamTactic: String = "",
    val scamExplanation: String = "",
    val scamReasons: List<String> = emptyList(),
    val urgencyLevel: String = "LOW",
    val callStartTimeMs: Long = 0L,
    val callDurationFormatted: String = "00:00"
)

object MonitorStateManager {
    private val _state = MutableStateFlow(UiMonitorState())
    val state = _state.asStateFlow()

    private var simulationJob: kotlinx.coroutines.Job? = null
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
        if (active) {
            hasAlertedForCurrentCall = false
            _state.update {
                it.copy(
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

            if (context != null && current.isScamDetected) {
                val incident = ScamIncident(
                    dateTimeFormatted = ScamHistoryRepository.formatCurrentDateTime(),
                    phoneNumber = current.callNumber.ifBlank { "Unknown Incoming" },
                    durationFormatted = durationStr,
                    scamType = current.scamTactic.ifBlank { "Fraudulent Phishing Call" },
                    scamScore = current.scamScore,
                    urgencyLevel = current.urgencyLevel,
                    explanation = current.scamExplanation.ifBlank { "Caller utilized high-pressure deception tactics to elicit sensitive information." },
                    tacticsUsed = current.scamReasons,
                    transcriptSnippet = current.transcriptHistory.lastOrNull()?.text ?: ""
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

    fun onPacketReceived(packet: PacketInfo) {
        _state.update {
            it.copy(
                totalPacketsReceived = it.totalPacketsReceived + 1,
                totalBytesReceived = it.totalBytesReceived + packet.sizeBytes,
                lastPacket = packet
            )
        }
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
    }

    fun addFinalTranscript(
        text: String,
        speaker: Speaker = Speaker.CALLER,
        timeMs: Long = System.currentTimeMillis()
    ) {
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
        com.example.scamcallmonitor.utils.AppLogger.i(
            "VOSK_STT",
            "Added transcript [${speaker.name} @ $timestamp]: \"$text\""
        )
    }

    fun updateGeminiStatus(enabled: Boolean) {
        _state.update {
            it.copy(isGeminiEnabled = enabled)
        }
    }

    fun updateScamEvaluation(
        isScam: Boolean,
        score: Int,
        tactic: String = "",
        reasons: List<String>,
        explanation: String = "",
        urgency: String
    ) {
        _state.update { current ->
            val mergedReasons = (current.scamReasons + reasons).distinct()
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
                scamTactic = if (tactic.isNotBlank()) tactic else current.scamTactic,
                scamExplanation = if (explanation.isNotBlank()) explanation else current.scamExplanation,
                scamReasons = mergedReasons,
                urgencyLevel = newUrgency
            )

            if ((updated.isScamDetected || newScore >= 50) && !hasAlertedForCurrentCall) {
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

    fun startSimulationScenario(
        context: Context,
        callerNumber: String,
        scenarioName: String,
        tactic: String,
        reasons: List<String>,
        explanation: String,
        script: List<Pair<Speaker, String>>,
        score: Int = 92,
        scope: kotlinx.coroutines.CoroutineScope
    ) {
        simulationJob?.cancel()
        clearTranscripts()
        val startTime = System.currentTimeMillis()
        _state.update {
            it.copy(
                isSimulation = true,
                simulationScenarioName = scenarioName,
                isCallActive = true,
                callNumber = callerNumber,
                callStartTimeMs = startTime,
                callDurationFormatted = "00:01",
                statusMessage = "Simulated Call ($scenarioName)"
            )
        }

        simulationJob = scope.launch(kotlinx.coroutines.Dispatchers.Default) {
            val totalLines = script.size
            script.forEachIndexed { index, (speaker, lineText) ->
                val pause = 1500L + (lineText.length * 28L).coerceAtMost(2500L)
                kotlinx.coroutines.delay(pause)
                val lineTime = System.currentTimeMillis()
                val elapsedSec = ((lineTime - startTime) / 1000).coerceAtLeast(1)
                val durFormatted = if (elapsedSec >= 60) "${elapsedSec / 60}m ${elapsedSec % 60}s" else "${elapsedSec}s"

                addFinalTranscript(
                    text = lineText,
                    speaker = speaker,
                    timeMs = lineTime
                )

                _state.update {
                    it.copy(callDurationFormatted = durFormatted)
                }

                if (index == 2 || (totalLines <= 3 && index == 1) || index == totalLines - 1) {
                    updateScamEvaluation(
                        isScam = true,
                        score = score,
                        tactic = tactic,
                        reasons = reasons,
                        explanation = explanation,
                        urgency = "HIGH"
                    )
                }
            }

            val totalSec = ((System.currentTimeMillis() - startTime) / 1000).coerceAtLeast(1)
            val finalDuration = if (totalSec >= 60) "${totalSec / 60}m ${totalSec % 60}s" else "${totalSec}s"

            val incident = ScamIncident(
                dateTimeFormatted = ScamHistoryRepository.formatCurrentDateTime(),
                phoneNumber = callerNumber,
                durationFormatted = finalDuration,
                scamType = tactic,
                scamScore = score,
                urgencyLevel = "HIGH",
                explanation = explanation,
                tacticsUsed = reasons,
                transcriptSnippet = script.filter { it.first == Speaker.CALLER }.takeLast(2).joinToString(" ") { it.second }
            )
            ScamHistoryRepository.save(context, incident)
        }
    }

    fun clearTranscripts() {
        simulationJob?.cancel()
        simulationJob = null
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
                urgencyLevel = "LOW",
                callDurationFormatted = "00:00"
            )
        }
    }

    fun resetStats() {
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
