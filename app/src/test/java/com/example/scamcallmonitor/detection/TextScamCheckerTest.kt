package com.example.scamcallmonitor.detection

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.io.File

class TextScamCheckerTest {

    private val asset = File("src/main/assets/scam_model.json")
    private val classifier: ScamClassifier? =
        if (asset.exists()) ScamClassifier.fromJson(asset.readText(Charsets.UTF_8)) else null

    @Test
    fun blankText_isSafe() {
        assertEquals(TextVerdict.SAFE, TextScamChecker.check("   ", classifier).verdict)
    }

    @Test
    fun otpDemand_isFlagged() {
        val r = TextScamChecker.check(
            "This is your bank. Your account will be blocked today. Share the OTP sent to your phone to complete KYC.",
            classifier
        )
        assertEquals(TextVerdict.SCAM, r.verdict)
    }

    @Test
    fun illegalParcel_isNotSafe() {
        val r = TextScamChecker.check(
            "Your FedEx parcel has illegal items, press 1 to talk to the officer",
            classifier
        )
        assertNotEquals(TextVerdict.SAFE, r.verdict)
    }

    @Test
    fun ordinaryMessage_isSafe() {
        val r = TextScamChecker.check("Hi, are we still meeting for lunch tomorrow at 1?", classifier)
        assertEquals(TextVerdict.SAFE, r.verdict)
    }
}
