package com.example.scamcallmonitor.detection.check

/** A detector verdict never authorizes a side effect. Help has its own session, even without input. */
internal enum class Effect { OPEN_HELP_DESTINATION, SHARE_CHECK_IN, SAVE_SUMMARY }

internal object ActionPolicy {
    fun allows(
        effect: Effect,
        source: Source,
        sessionId: String,
        activeId: String?,
        userGesture: Boolean,
        consent: Boolean,
        reviewedMedia: Boolean = false
    ): Boolean {
        if (!userGesture || !consent || sessionId.isBlank() || sessionId != activeId) return false
        return when (effect) {
            Effect.OPEN_HELP_DESTINATION, Effect.SHARE_CHECK_IN -> source == Source.MANUAL
            Effect.SAVE_SUMMARY -> source in setOf(Source.MANUAL, Source.TEXT, Source.SHARED, Source.QR) ||
                (reviewedMedia && source in setOf(Source.OCR, Source.RECORDING))
        }
    }
}
