package com.example.scamcallmonitor.history

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class IncidentInsightsTest {

    private fun inc(number: String, type: String = "Courier / Parcel Scam", ts: Long = 0L, said: String = "") = ScamIncident(
        timestampMs = ts, dateTimeFormatted = "1 Dec 2026, 08:45 PM", phoneNumber = number, durationFormatted = "43s",
        scamType = type, scamScore = 92, urgencyLevel = "HIGH", explanation = "Asked for OTP.",
        tacticsUsed = listOf("Asks for OTP / PIN / CVV"), transcriptSnippet = said
    )

    @Test
    fun repeatCallers_matchAcrossFormats() {
        assertEquals("9876543210", IncidentInsights.callerKey("+91 98765 43210"))
        assertEquals("9876543210", IncidentInsights.callerKey("098765-43210"))
        assertNull(IncidentInsights.callerKey("Unknown Incoming"))
        val counts = IncidentInsights.repeatCounts(listOf(inc("+91 98765 43210"), inc("9876543210"), inc("Unknown Incoming")))
        assertEquals(2, counts["9876543210"])
    }

    @Test
    fun search_byNumberDigitsOrWords() {
        val i = inc("+91 98765 43210", said = "Join our Telegram group")
        assertTrue(IncidentInsights.matchesSearch(i, "98765"))
        assertTrue(IncidentInsights.matchesSearch(i, "telegram"))
        assertTrue(IncidentInsights.matchesSearch(i, "courier otp"))
        assertFalse(IncidentInsights.matchesSearch(i, "lottery"))
        assertTrue(IncidentInsights.matchesSearch(i, "  "))
    }

    @Test
    fun groupByDay_newestFirst() {
        val zone = ZoneId.of("Asia/Kolkata")
        val day = 24L * 60 * 60 * 1000
        val base = java.time.ZonedDateTime.of(2026, 12, 1, 20, 0, 0, 0, zone).toInstant().toEpochMilli()
        val groups = IncidentInsights.groupByDay(listOf(inc("1", ts = base - day), inc("2", ts = base), inc("3", ts = base - 60_000)), zone)
        assertEquals(2, groups.size)
        assertEquals(listOf("2", "3"), groups[0].second.map { it.phoneNumber })
    }

    @Test
    fun reportText_containsTheEssentials() {
        val text = IncidentInsights.reportText(inc("+91 98765 43210", said = "share the OTP"))
        listOf("+91 98765 43210", "1 Dec 2026", "Courier / Parcel Scam", "92%", "share the OTP").forEach {
            assertTrue(it, text.contains(it))
        }
    }
}
