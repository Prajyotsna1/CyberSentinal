package com.example.scamcallmonitor.alerts

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OwnWarningFilterTest {

    @Test
    fun capturedWarningFromRealCall_isRecognised() {
        // Seen in a real test call's transcript on 2026-12-01 (Whisper, cut off mid-sentence).
        assertTrue(OwnWarningFilter.matches("This call may be a scam. Do not share any of-"))
        assertTrue(OwnWarningFilter.matches("सावधान! यह कॉल धोखाधड़ी हो सकती है।"))
    }

    @Test
    fun callerSpeech_isNotFiltered() {
        assertFalse(OwnWarningFilter.matches("Please share the OTP you received to update your KYC"))
        assertFalse(OwnWarningFilter.matches("Hi we are hiring for a part-time work from home"))
        assertFalse(OwnWarningFilter.matches("ok"))
    }
}
