/*
 * ScamCallMonitor: Live Cellular Call Audio Capture Prototype
 * Adapted from ShizuCallRecorder (GPL-3.0)
 */

package com.example.scamcallmonitor.integrations.scrcpy

/**
 * Audio codecs supported by scrcpy-server.
 */
enum class ScrcpyAudioCodec(
    val cliKey: String,
    val codecFourCC: Int,
    val defaultBitRate: Int
) {
    /**
     * Opus codec — preferred for voice calls. Low bit rate (16 kbps), high intelligibility.
     * FourCC: ASCII "opus" = 0x6F707573.
     */
    OPUS(
        cliKey = "opus",
        codecFourCC = 0x6F707573,
        defaultBitRate = 64000
    ),

    /**
     * AAC codec.
     * FourCC: ASCII "\0aac" = 0x00616163.
     */
    AAC(
        cliKey = "aac",
        codecFourCC = 0x00616163,
        defaultBitRate = 32000
    );

    companion object {
        fun fromKey(key: String): ScrcpyAudioCodec =
            entries.firstOrNull { it.cliKey.equals(key, ignoreCase = true) } ?: OPUS

        fun fromFourCC(fourCC: Int): ScrcpyAudioCodec =
            entries.firstOrNull { it.codecFourCC == fourCC } ?: OPUS
    }
}
