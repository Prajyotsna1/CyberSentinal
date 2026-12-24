/*
 * CyberSentinel: History helpers - search, repeat callers, day grouping, summary and the
 * complaint text for reporting. Pure Kotlin (no Android) so every rule is unit-tested.
 */

package com.example.scamcallmonitor.history

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

object IncidentInsights {

    private const val DAY_MS = 24L * 60 * 60 * 1000

    /** Last 10 digits of a phone number, or null for "Unknown" / hidden numbers. */
    fun callerKey(number: String): String? {
        val digits = number.filter { it.isDigit() }
        return if (digits.length >= 6) digits.takeLast(10) else null
    }

    /** How many incidents each caller has (by [callerKey]). */
    fun repeatCounts(incidents: List<ScamIncident>): Map<String, Int> =
        incidents.mapNotNull { callerKey(it.phoneNumber) }.groupingBy { it }.eachCount()

    /** Number (digits anywhere in it) or any word of the type, explanation, signs or what was said. */
    fun matchesSearch(incident: ScamIncident, query: String): Boolean {
        val q = query.trim()
        if (q.isEmpty()) return true
        val qDigits = q.filter { it.isDigit() }
        if (qDigits.length >= 3 && incident.phoneNumber.filter { it.isDigit() }.contains(qDigits)) return true
        val haystack = buildString {
            append(incident.phoneNumber).append(' ')
            append(incident.scamType).append(' ')
            append(incident.explanation).append(' ')
            append(incident.transcriptSnippet).append(' ')
            incident.tacticsUsed.forEach { append(it).append(' ') }
        }.lowercase()
        return q.lowercase().split(Regex("\\s+")).all { it in haystack }
    }

    /** Incidents grouped by local calendar day, newest day first, newest incident first within a day. */
    fun groupByDay(incidents: List<ScamIncident>, zone: ZoneId = ZoneId.systemDefault()): List<Pair<LocalDate, List<ScamIncident>>> =
        incidents.sortedByDescending { it.timestampMs }
            .groupBy { Instant.ofEpochMilli(it.timestampMs).atZone(zone).toLocalDate() }
            .toList()

    data class Summary(val total: Int, val lastSevenDays: Int, val mostCommon: IncidentCategory?)

    fun summary(incidents: List<ScamIncident>, now: Long = System.currentTimeMillis()) = Summary(
        total = incidents.size,
        lastSevenDays = incidents.count { now - it.timestampMs <= 7 * DAY_MS },
        mostCommon = IncidentFilters.categoryCounts(incidents).firstOrNull()?.first
    )

    /** Complaint text for 1930 / cybercrime.gov.in (English, the language the portal works in). */
    fun reportText(incident: ScamIncident): String = buildString {
        appendLine("Cyber fraud call report (recorded by CyberSentinel)")
        appendLine()
        appendLine("Caller number: ${incident.phoneNumber}")
        appendLine("Date & time: ${incident.dateTimeFormatted}")
        appendLine("Call duration: ${incident.durationFormatted}")
        appendLine("Type of scam: ${incident.scamType}")
        appendLine("Risk score: ${incident.scamScore}%")
        if (incident.explanation.isNotBlank()) appendLine("What happened: ${incident.explanation}")
        if (incident.tacticsUsed.isNotEmpty()) appendLine("Warning signs: ${incident.tacticsUsed.joinToString("; ")}")
        if (incident.timeline.isNotEmpty()) {
            appendLine()
            appendLine("How the call developed (time from start of call):")
            incident.timeline.forEachIndexed { i, e ->
                appendLine("${i + 1}. ${com.example.scamcallmonitor.detection.ScamTimeline.formatOffset(e.offsetMs)} - ${e.category.label}: \"${e.quote}\"")
            }
        } else if (incident.transcriptSnippet.isNotBlank()) {
            appendLine("What the caller said: \"${incident.transcriptSnippet}\"")
        }
    }.trimEnd()
}
