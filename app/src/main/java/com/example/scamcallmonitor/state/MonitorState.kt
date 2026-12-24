package com.example.scamcallmonitor.state

import com.example.scamcallmonitor.detection.check.CheckState
import com.example.scamcallmonitor.detection.check.Level

internal enum class Speaker { CALLER, USER }

internal data class TranscriptEntry(val speaker: Speaker, val text: String, val second: Int)

internal data class UiMonitorState(
    val scenario: DemoScenario? = null,
    val elapsedSeconds: Int = 0,
    val transcriptHistory: List<TranscriptEntry> = emptyList(),
    val check: CheckState? = null,
    val finished: Boolean = false
) {
    val isSimulation get() = scenario != null
    val isScamDetected get() = check?.decision?.level == Level.DANGER
}

internal enum class DemoScenario { COURIER, BANK, POLICE, ADVICE }
