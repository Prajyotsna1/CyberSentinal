package com.example.scamcallmonitor.state

import com.example.scamcallmonitor.detection.check.CheckState
import com.example.scamcallmonitor.detection.check.EvidenceReader
import com.example.scamcallmonitor.detection.check.Source
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Only synthetic caller lines feed the shared detector. No phone, storage or outbound adapters. */
internal class DemoPlayer {
    companion object { const val LINE_SECONDS = 3 }

    private val frames = MutableStateFlow(UiMonitorState())
    val state = frames.asStateFlow()
    private var playback: Job? = null
    private val busy = MutableStateFlow(false)
    val callBusy = busy.asStateFlow()

    fun onCallChanged(inCall: Boolean) {
        busy.value = inCall
        if (inCall) stop()
    }

    fun stop() {
        playback?.cancel()
        playback = null
        frames.value = UiMonitorState()
    }

    fun clearTranscript() {
        frames.value = state.value.copy(transcriptHistory = emptyList())
    }

    fun startSimulationScenario(scenario: DemoScenario, script: List<Pair<Speaker, String>>, scope: CoroutineScope) {
        if (busy.value) return
        stop()
        val session = CheckState(0)
        frames.value = UiMonitorState(scenario = scenario, check = session)
        playback = scope.launch {
            for ((index, line) in script.withIndex()) {
                repeat(LINE_SECONDS) {
                    delay(1000)
                    frames.value = state.value.copy(elapsedSeconds = state.value.elapsedSeconds + 1)
                }
                val frame = state.value
                val check = frame.check ?: return@launch
                val (speaker, text) = line
                val atMs = frame.elapsedSeconds * 1000L
                val next = if (speaker == Speaker.CALLER) {
                    val item = EvidenceReader.message(text, "${session.id}/$index", Source.PRACTICE, atMs)
                    check.copy(items = check.items + item, revision = check.revision + 1, lastActive = atMs)
                } else check
                frames.value = frame.copy(
                    transcriptHistory = frame.transcriptHistory + TranscriptEntry(speaker, text, frame.elapsedSeconds),
                    check = next,
                    finished = index == script.lastIndex
                )
            }
        }
    }
}
