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

data class ScamIncident(
    val id: String = UUID.randomUUID().toString(),
    val timestampMs: Long = System.currentTimeMillis(),
    val dateTimeFormatted: String,
    val phoneNumber: String,
    val durationFormatted: String,
    val scamType: String,
    val scamScore: Int,
    val urgencyLevel: String,
    val explanation: String,
    val tacticsUsed: List<String>,
    val transcriptSnippet: String = "",
    /** How the scam developed during the call; empty for records saved before this existed. */
    val timeline: List<com.example.scamcallmonitor.detection.TimelineEvent> = emptyList()
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("timestampMs", timestampMs)
        put("dateTimeFormatted", dateTimeFormatted)
        put("phoneNumber", phoneNumber)
        put("durationFormatted", durationFormatted)
        put("scamType", scamType)
        put("scamScore", scamScore)
        put("urgencyLevel", urgencyLevel)
        put("explanation", explanation)
        put("transcriptSnippet", transcriptSnippet)
        val tacticsArray = JSONArray()
        tacticsUsed.forEach { tacticsArray.put(it) }
        put("tacticsUsed", tacticsArray)
        if (timeline.isNotEmpty()) put("timeline", com.example.scamcallmonitor.detection.ScamTimeline.toJson(timeline))
    }

    companion object {
        fun fromJson(json: JSONObject): ScamIncident {
            val tactics = mutableListOf<String>()
            val tacticsArr = json.optJSONArray("tacticsUsed")
            if (tacticsArr != null) {
                for (i in 0 until tacticsArr.length()) {
                    tactics.add(tacticsArr.getString(i))
                }
            }
            return ScamIncident(
                id = json.optString("id", UUID.randomUUID().toString()),
                timestampMs = json.optLong("timestampMs", System.currentTimeMillis()),
                dateTimeFormatted = json.optString("dateTimeFormatted", "Unknown Date"),
                phoneNumber = json.optString("phoneNumber", "Unknown Number"),
                durationFormatted = json.optString("durationFormatted", "0m 0s"),
                scamType = json.optString("scamType", "Voice Phishing"),
                scamScore = json.optInt("scamScore", 80),
                urgencyLevel = json.optString("urgencyLevel", "HIGH"),
                explanation = json.optString("explanation", "Detected fraudulent social engineering pattern."),
                tacticsUsed = tactics,
                transcriptSnippet = json.optString("transcriptSnippet", ""),
                timeline = com.example.scamcallmonitor.detection.ScamTimeline.fromJson(json.optJSONArray("timeline"))
            )
        }
    }
}

object ScamHistoryRepository {
    private const val PREFS_NAME = "cybersentinel_threat_history"
    private const val KEY_INCIDENTS = "recorded_scam_incidents"

    private val dateFormatter = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US)

    fun formatCurrentDateTime(): String =
        dateFormatter.format(Date()).replace("am", "AM").replace("pm", "PM")

    fun getAll(context: Context): List<ScamIncident> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val rawJson = prefs.getString(KEY_INCIDENTS, null) ?: return seedDefaultsIfEmpty(context)

        return try {
            val arr = JSONArray(rawJson)
            val list = mutableListOf<ScamIncident>()
            for (i in 0 until arr.length()) {
                list.add(ScamIncident.fromJson(arr.getJSONObject(i)))
            }
            list.sortedByDescending { it.timestampMs }
        } catch (e: Exception) {
            seedDefaultsIfEmpty(context)
        }
    }

    fun save(context: Context, incident: ScamIncident) {
        val current = getAll(context).toMutableList()
        // Avoid duplicate ID if updating
        current.removeAll { it.id == incident.id }
        current.add(0, incident)

        persist(context, current)
        com.example.scamcallmonitor.cloud.CloudSync.onSaved(incident)
    }

    fun delete(context: Context, id: String) {
        val current = getAll(context).filter { it.id != id }
        persist(context, current)
        com.example.scamcallmonitor.cloud.CloudSync.onDeleted(id)
    }

    fun clear(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_INCIDENTS, "[]").apply()
        com.example.scamcallmonitor.cloud.CloudSync.onCleared()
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

    fun seedDefaultsIfEmpty(context: Context): List<ScamIncident> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val t1 = System.currentTimeMillis() - 7200000
        val t2 = System.currentTimeMillis() - 86400000
        val initial = listOf(
            ScamIncident(
                id = "sample_courier_01",
                timestampMs = t1,
                dateTimeFormatted = dateFormatter.format(Date(t1)).replace("am", "AM").replace("pm", "PM"),
                phoneNumber = "+91 98451 22891",
                durationFormatted = "1m 35s",
                scamType = "Courier Impersonation & OTP Harvesting",
                scamScore = 92,
                urgencyLevel = "HIGH",
                explanation = "Caller impersonates an e-commerce courier service, manufacturing an undelivered parcel issue to pressure the recipient into surrendering an SMS cancellation PIN. Legitimate delivery couriers never request verification PINs over the phone.",
                tacticsUsed = listOf("Courier Pretexting", "SMS PIN / OTP Demand", "Urgent Cancellation Threat"),
                transcriptSnippet = "Sir your Amazon courier could not be delivered. Please share the 4-digit verification PIN just sent to your phone or the shipment will be cancelled."
            ),
            ScamIncident(
                id = "sample_kyc_02",
                timestampMs = t2,
                dateTimeFormatted = dateFormatter.format(Date(t2)).replace("am", "AM").replace("pm", "PM"),
                phoneNumber = "+91 80234 99120",
                durationFormatted = "2m 48s",
                scamType = "Bank KYC Suspension Phishing",
                scamScore = 96,
                urgencyLevel = "HIGH",
                explanation = "Caller posed as a Senior Security Officer from ICICI Bank, threatening that the recipient's bank account and UPI would be permanently suspended within 15 minutes unless they complete emergency KYC by disclosing an SMS security token.",
                tacticsUsed = listOf("Bank Authority Impersonation", "Account Freezing Threat", "Immediate OTP Demand"),
                transcriptSnippet = "This is ICICI central verification desk. Your KYC has expired. Your account will be frozen in 15 minutes unless you verify your identity with the 6-digit code."
            )
        )
        persist(context, initial)
        return initial
    }
}
