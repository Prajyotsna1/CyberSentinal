package com.example.scamcallmonitor.ai

import android.content.Context

/** Legacy callers cannot read a stored key or activate cloud audio in this build. */
object GeminiApiKeyManager {
    const val CALL_AUDIO_UPLOADS = false

    @Suppress("UNUSED_PARAMETER")
    fun isCloudActive(context: Context) = CALL_AUDIO_UPLOADS

    @Suppress("UNUSED_PARAMETER")
    fun getApiKey(context: Context): String? = null
}
