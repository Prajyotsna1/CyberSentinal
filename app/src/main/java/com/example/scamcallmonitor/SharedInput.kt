package com.example.scamcallmonitor

import android.content.Intent
import com.example.scamcallmonitor.detection.TextScamChecker
import com.example.scamcallmonitor.detection.check.Limitation

/** Accept a single text payload. Never coerce a Uri, dereference a provider or retain sender spans. */
internal class SharedInput private constructor(val text: String?, val limitation: Limitation?) {
    companion object {
        private fun invalid(reason: Limitation = Limitation.UNSUPPORTED) = SharedInput(null, reason)

        fun from(intent: Intent): SharedInput {
            try {
                if (intent.action != Intent.ACTION_SEND || intent.type != "text/plain" ||
                    intent.data != null || intent.hasExtra(Intent.EXTRA_STREAM)) return invalid()
                val clip = intent.clipData
                if (clip != null && clip.itemCount != 1) return invalid()
                val item = clip?.getItemAt(0)
                if (item != null && (item.uri != null || item.intent != null || item.text == null)) return invalid()
                val extra = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)
                val value = extra ?: item?.text ?: return invalid()
                if (value.length > TextScamChecker.MAX_CHARS) return invalid(Limitation.TOO_LONG)
                if (value.isBlank() || (item != null && !value.contentEquals(item.text))) return invalid()
                return SharedInput(value.toString(), null)
            } catch (_: RuntimeException) {
                // Malformed parcel or unsupported sender-provided span.
                return invalid()
            }
        }
    }
}
