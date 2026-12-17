package com.example.scamcallmonitor.detection

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class OtpDetectorTest {

    @Test
    fun upiOtp_extractsCodeAmountAndPurpose() {
        val info = OtpDetector.analyze("482913 is your OTP for UPI txn of Rs 4,999 to QUICKPAY. Do not share.")
        assertNotNull(info)
        assertEquals("482913", info!!.code)
        assertEquals("₹4,999", info.amount)
        assertEquals("UPI / bank transaction", info.purpose)
        assertEquals("••••13", info.maskedCode)
    }

    @Test
    fun amountBeforeCode_doesNotGetPickedAsCode() {
        val info = OtpDetector.analyze("Rs.12500.00 debit on card XX1234. OTP is 7721 valid for 10 min")
        assertEquals("7721", info?.code)
    }

    @Test
    fun googleStyleCode() {
        assertEquals("123456", OtpDetector.analyze("G-123456 is your Google verification code.")?.code)
    }

    @Test
    fun whatsappCode_recognisesPurpose() {
        val info = OtpDetector.analyze("Your WhatsApp code: 845221. Don't share this code with others")
        assertEquals("845221", info?.code)
        assertEquals("registering your WhatsApp on another phone", info?.purpose)
    }

    @Test
    fun hindiOtp() {
        assertEquals("5531", OtpDetector.analyze("आपका ओटीपी 5531 है। इसे किसी के साथ साझा न करें।")?.code)
    }

    @Test
    fun ordinarySms_isIgnored() {
        assertNull(OtpDetector.analyze("Your order 40213 has been shipped and will arrive tomorrow"))
        assertNull(OtpDetector.analyze("Happy birthday! Party at 7pm"))
    }
}
