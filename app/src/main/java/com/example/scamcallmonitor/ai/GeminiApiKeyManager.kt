/*
 * ScamCallMonitor: Gemini API Key Storage Manager
 */

package com.example.scamcallmonitor.ai

import android.content.Context
import android.content.SharedPreferences

object GeminiApiKeyManager {

    private const val PREFS_NAME = "gemini_config_prefs"
    private const val KEY_GEMINI_API_KEY = "gemini_api_key"
    const val DEFAULT_API_KEY = ""

    private fun getPrefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun getApiKey(context: Context): String? {
        val key = getPrefs(context).getString(KEY_GEMINI_API_KEY, null)?.trim()
        if (!key.isNullOrBlank()) return key
        return if (DEFAULT_API_KEY.isNotBlank()) DEFAULT_API_KEY else null
    }

    fun setApiKey(context: Context, key: String) {
        getPrefs(context).edit().putString(KEY_GEMINI_API_KEY, key.trim()).apply()
    }

    fun clearApiKey(context: Context) {
        getPrefs(context).edit().remove(KEY_GEMINI_API_KEY).apply()
    }

    fun hasValidKey(context: Context): Boolean {
        return !getApiKey(context).isNullOrBlank()
    }
}
