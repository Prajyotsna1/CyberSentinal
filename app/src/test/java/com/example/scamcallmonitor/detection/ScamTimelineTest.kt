package com.example.scamcallmonitor.detection

import com.example.scamcallmonitor.detection.OfflineScamScorer.Category
import com.example.scamcallmonitor.history.IncidentInsights
import com.example.scamcallmonitor.history.ScamIncident
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScamTimelineTest {

    /** The digital-arrest example from the feature request. */
    private val digitalArrest = listOf(
        5_000L to "Hello, am I speaking with Mr Sharma?",
        12_000L to "I am calling from the Mumbai Police cyber cell.",
        38_000L to "Your Aadhaar is connected to an illegal transaction.",
        65_000L to "Do not disconnect this call or inform your family.",
        92_000L to "Transfer the amount to verify your account."
    )

    @Test
    fun digitalArrestDevelopsInFourSteps() {
        val events = ScamTimeline.build(digitalArrest)
        assertEquals(listOf("00:12", "00:38", "01:05", "01:32"), events.map { ScamTimeline.formatOffset(it.offsetMs) })
        assertEquals(
            listOf(Category.AUTHORITY, Category.ARREST_THREAT, Category.SECRECY, Category.PAYMENT),
            events.map { it.category }
        )
        assertEquals(
            listOf(TimelineSeverity.SUSPICIOUS, TimelineSeverity.HIGH_RISK, TimelineSeverity.WARNING, TimelineSeverity.CRITICAL),
            events.map { it.severity }
        )
        // The Aadhaar line is a threat first, an ID request second.
        assertEquals(listOf(Category.IDENTITY_DOCS), events[1].alsoCategories)
        assertEquals("I am calling from the Mumbai Police cyber cell.", events[0].quote)
    }

    @Test
    fun repeatedSignDoesNotAddAnEvent() {
        val events = ScamTimeline.build(listOf(0L to "Tell me the OTP.", 9_000L to "Share the OTP please."))
        assertEquals(1, events.size)
        assertEquals(0L, events[0].offsetMs)
    }

    @Test
    fun linkedFollowUpIsMarked() {
        val events = ScamTimeline.build(
            listOf(0L to "You will get a six digit code now.", 20_000L to "Read it out to me.")
        )
        val last = events.last()
        assertEquals(Category.OTP_REQUEST, last.category)
        assertTrue(last.linked)
    }

    @Test
    fun storedOnPhoneAndInCloudWithoutLoss() {
        val events = ScamTimeline.build(digitalArrest)
        assertEquals(events, ScamTimeline.fromJson(ScamTimeline.toJson(events)))
        assertEquals(events, ScamTimeline.fromMaps(ScamTimeline.toMaps(events)))

        val incident = ScamIncident(
            dateTimeFormatted = "3 Dec 2026", phoneNumber = "+911234567890", durationFormatted = "1m 40s",
            scamType = "Fake Police / Illegal Parcel Scam", scamScore = 97, urgencyLevel = "HIGH",
            explanation = "", tacticsUsed = emptyList(), timeline = events
        )
        val back = ScamIncident.fromJson(JSONObject(incident.toJson().toString()))
        assertEquals(events, back.timeline)
        // Records saved before timelines existed still load.
        val old = JSONObject(incident.toJson().toString()).apply { remove("timeline") }
        assertTrue(ScamIncident.fromJson(old).timeline.isEmpty())

        val report = IncidentInsights.reportText(incident)
        assertTrue(report, report.contains("4. 01:32 - Demands payment or money transfer"))
    }

    @Test
    fun evidenceWindowPullsStrongestLinesFromAcrossTheCall() {
        val lines = listOf("I am from CBI.") + List(10) { "Yes, go on." } + listOf("Transfer the money to the safe account.")
        val ctx = ConversationContextAnalyzer.analyze(lines)
        val window = ConversationContextAnalyzer.evidenceWindow(lines, ctx)
        assertEquals("I am from CBI. Transfer the money to the safe account.", window)
    }
}
