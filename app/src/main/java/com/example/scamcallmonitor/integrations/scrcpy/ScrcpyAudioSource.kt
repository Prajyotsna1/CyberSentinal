/*
 * ScamCallMonitor: Live Cellular Call Audio Capture Prototype
 * Adapted from ShizuCallRecorder (GPL-3.0)
 */

package com.example.scamcallmonitor.integrations.scrcpy

/**
 * Audio sources supported by scrcpy-server.
 */
enum class ScrcpyAudioSource(
    val cliKey: String,
    val description: String
) {
    /**
     * VOICE_COMMUNICATION: Tuned for VoIP / call audio with echo cancellation.
     */
    VOICE_COMMUNICATION(
        cliKey = "mic-voice-communication",
        description = "Voice communication microphone (tuned for calls)"
    ),

    /**
     * VOICE_CALL: Cellular uplink + downlink stream. Requires CAPTURE_AUDIO_OUTPUT (privileged).
     */
    VOICE_CALL(
        cliKey = "voice-call",
        description = "Voice call audio (uplink + downlink)"
    ),

    /**
     * MIC: Standard microphone.
     */
    MIC(
        cliKey = "mic",
        description = "Standard device microphone"
    );

    companion object {
        fun fromKey(key: String): ScrcpyAudioSource =
            entries.firstOrNull { it.cliKey.equals(key, ignoreCase = true) } ?: VOICE_COMMUNICATION
    }
}
