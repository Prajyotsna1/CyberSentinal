package com.example.scamcallmonitor

import android.content.Intent
import android.net.Uri
import com.example.scamcallmonitor.phone.*
import org.junit.Assert.*
import org.junit.Test

class DialDeviceTest {
    @Test fun acceptsPlainTelForReviewOnly() {
        val request = Intent(Intent.ACTION_DIAL, Uri.parse("tel:%2B91-555-0100"))
        assertEquals("+915550100", requestedDigits(request))
        assertEquals("", requestedDigits(request.addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)))
        for (value in listOf("tel://5550100", "tel:5550100#2", "tel:*123%23", "tel:55%2C123", "sip:a@b", "tel:123;ext=1")) {
            assertEquals("", requestedDigits(Intent(Intent.ACTION_DIAL, Uri.parse(value))))
        }
        assertEquals("", requestedDigits(Intent(Intent.ACTION_CALL, Uri.parse("tel:5550100"))))
    }
}
