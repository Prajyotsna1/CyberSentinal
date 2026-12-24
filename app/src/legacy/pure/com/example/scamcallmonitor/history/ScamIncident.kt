package com.example.scamcallmonitor.history

import org.json.JSONArray
import org.json.JSONObject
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

