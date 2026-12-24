/*
 * CyberSentinel: History filters (scam type + date). Pure Kotlin so the rules are unit-tested.
 *
 * Stored incidents carry free-text scam types from different sources over time (our model,
 * keyword rules, Gemini, demo scripts, older app versions), e.g. "Courier Impersonation & OTP
 * Harvesting" or "Digital Arrest / Fake Police". [IncidentCategory.of] maps them all onto one
 * fixed set of groups, using the same labelling rule as the model: a parcel with illegal items /
 * police / customs / arrest is FAKE_POLICE, not COURIER.
 */

package com.example.scamcallmonitor.history

import java.time.Instant
import java.time.ZoneId

enum class DateRange { ALL, TODAY, LAST_7_DAYS, LAST_30_DAYS }

object IncidentFilters {

    fun apply(
        incidents: List<ScamIncident>,
        category: IncidentCategory?,
        range: DateRange,
        now: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault()
    ): List<ScamIncident> = incidents.filter { inc ->
        (category == null || IncidentCategory.of(inc.scamType) == category) && inRange(inc.timestampMs, range, now, zone)
    }

    /** Categories present in [incidents] with their counts, most frequent first. */
    fun categoryCounts(incidents: List<ScamIncident>): List<Pair<IncidentCategory, Int>> =
        incidents.groupingBy { IncidentCategory.of(it.scamType) }.eachCount()
            .toList().sortedWith(compareByDescending<Pair<IncidentCategory, Int>> { it.second }.thenBy { it.first.ordinal })

    private fun inRange(ts: Long, range: DateRange, now: Long, zone: ZoneId): Boolean = when (range) {
        DateRange.ALL -> true
        DateRange.TODAY -> Instant.ofEpochMilli(ts).atZone(zone).toLocalDate() == Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        DateRange.LAST_7_DAYS -> now - ts <= 7L * DAY_MS
        DateRange.LAST_30_DAYS -> now - ts <= 30L * DAY_MS
    }

    private const val DAY_MS = 24L * 60 * 60 * 1000
}
