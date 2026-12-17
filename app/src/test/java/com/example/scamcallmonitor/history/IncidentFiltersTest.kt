package com.example.scamcallmonitor.history

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId

class IncidentFiltersTest {

    @Test
    fun storedTypeNames_mapToOneGroup() {
        // Real names found in History on the test phone, from different sources and app versions.
        val cases = mapOf(
            "Courier Impersonation & OTP Harvesting" to IncidentCategory.COURIER,
            "Courier / Parcel Scam" to IncidentCategory.COURIER,
            "Bank Authority Impersonation & OTP Harvesting" to IncidentCategory.BANK_KYC,
            "Bank KYC / Account-Block Scam" to IncidentCategory.BANK_KYC,
            "Digital Arrest / Fake Police" to IncidentCategory.FAKE_POLICE,
            "Fake Police / Illegal Parcel Scam" to IncidentCategory.FAKE_POLICE, // parcel, but police wins
            "Digital Arrest & Police Extortion" to IncidentCategory.FAKE_POLICE,
            "Fake Job / Online Task Scam" to IncidentCategory.JOB_TASK,
            "Investment / Trading Scam" to IncidentCategory.INVESTMENT,
            "Loan / Lottery / Refund Bait" to IncidentCategory.LOAN_LOTTERY,
            "OTP Harvesting (OTP received during call)" to IncidentCategory.OTP_DURING_CALL,
            "None" to IncidentCategory.OTHER,
            "Fraudulent Phishing Call" to IncidentCategory.OTHER,
        )
        cases.forEach { (name, expected) -> assertEquals(name, expected, IncidentCategory.of(name)) }
    }

    private fun incident(type: String, ageDays: Double, now: Long) = ScamIncident(
        timestampMs = now - (ageDays * 24 * 60 * 60 * 1000).toLong(),
        dateTimeFormatted = "", phoneNumber = "", durationFormatted = "", scamType = type,
        scamScore = 90, urgencyLevel = "HIGH", explanation = "", tacticsUsed = emptyList()
    )

    @Test
    fun filtersCombine_andNoFilterReturnsEverything() {
        val zone = ZoneId.of("Asia/Kolkata")
        val now = java.time.ZonedDateTime.of(2026, 12, 1, 20, 0, 0, 0, zone).toInstant().toEpochMilli()
        val all = listOf(
            incident("Courier / Parcel Scam", 0.1, now),
            incident("Fake Job / Online Task Scam", 0.2, now),
            incident("Courier / Parcel Scam", 3.0, now),
            incident("Bank KYC / Account-Block Scam", 20.0, now),
            incident("Courier / Parcel Scam", 40.0, now),
        )
        assertEquals(5, IncidentFilters.apply(all, null, DateRange.ALL, now, zone).size)
        assertEquals(2, IncidentFilters.apply(all, null, DateRange.TODAY, now, zone).size)
        assertEquals(3, IncidentFilters.apply(all, null, DateRange.LAST_7_DAYS, now, zone).size)
        assertEquals(4, IncidentFilters.apply(all, null, DateRange.LAST_30_DAYS, now, zone).size)
        assertEquals(3, IncidentFilters.apply(all, IncidentCategory.COURIER, DateRange.ALL, now, zone).size)
        assertEquals(2, IncidentFilters.apply(all, IncidentCategory.COURIER, DateRange.LAST_7_DAYS, now, zone).size)
        assertEquals(IncidentCategory.COURIER to 3, IncidentFilters.categoryCounts(all).first())
    }
}
