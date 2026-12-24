/*
 * CyberSentinel: Persistent Threat History Repository
 * Stores detected scam incidents with date, time, duration, phone number, tactics, and forensic breakdown.
 */

package com.example.scamcallmonitor.history

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

object ScamHistoryRepository {
    private const val PREFS_NAME = "cybersentinel_threat_history"
    private const val KEY_INCIDENTS = "recorded_scam_incidents"

    private val sampleIds = setOf("sample_courier_01", "sample_kyc_02")
    private val dateFormatter = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US)

    fun formatCurrentDateTime(): String =
        dateFormatter.format(Date()).replace("am", "AM").replace("pm", "PM")

    fun getAll(context: Context): List<ScamIncident> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return try {
            val rawJson = prefs.getString(KEY_INCIDENTS, null) ?: return emptyList()
            val arr = JSONArray(rawJson)
            val list = mutableListOf<ScamIncident>()
            for (i in 0 until arr.length()) {
                val record = arr.getJSONObject(i)
                if (record.optString("id") !in sampleIds) list.add(ScamIncident.fromJson(record))
            }
            list.sortedByDescending { it.timestampMs }
        } catch (e: Exception) {
            // Leave unreadable legacy records intact for explicit review or deletion.
            emptyList()
        }
    }

    fun save(context: Context, incident: ScamIncident) {
        val current = getAll(context).toMutableList()
        // Avoid duplicate ID if updating
        current.removeAll { it.id == incident.id }
        current.add(0, incident)

        persist(context, current)
    }

    fun delete(context: Context, id: String) {
        val current = getAll(context).filter { it.id != id }
        persist(context, current)
    }

    fun clear(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_INCIDENTS, "[]").apply()
    }

    /**
     * Adds cloud records that are not on this phone yet. Never removes or overwrites a local record.
     * @return how many were added.
     */
    @Synchronized
    fun mergeFromCloud(context: Context, cloud: List<ScamIncident>): Int {
        val current = getAll(context)
        val known = current.mapTo(HashSet()) { it.id }
        val missing = cloud.filter { it.id !in known }
        if (missing.isEmpty()) return 0
        persist(context, (current + missing).sortedByDescending { it.timestampMs })
        return missing.size
    }

    private fun persist(context: Context, incidents: List<ScamIncident>) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val arr = JSONArray()
        incidents.forEach { arr.put(it.toJson()) }
        prefs.edit().putString(KEY_INCIDENTS, arr.toString()).apply()
    }
}
