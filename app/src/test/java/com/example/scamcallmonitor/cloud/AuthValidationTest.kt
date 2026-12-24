package com.example.scamcallmonitor.cloud

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthValidationTest {

    @Test
    fun gmail_accepted() {
        assertTrue(AuthValidation.isGmail("prajyotsna01@gmail.com"))
        assertTrue(AuthValidation.isGmail("  First.Last+tag@Gmail.com "))
        assertTrue(AuthValidation.isGmail("someone@googlemail.com"))
    }

    @Test
    fun nonGmail_rejected() {
        assertFalse(AuthValidation.isGmail("user@yahoo.com"))
        assertFalse(AuthValidation.isGmail("user@college.edu"))
        assertFalse(AuthValidation.isGmail("user@gmail.com.evil.in"))
        assertFalse(AuthValidation.isGmail("@gmail.com"))
        assertFalse(AuthValidation.isGmail(""))
    }

    @Test
    fun indianMobile_normalized() {
        assertEquals("+919876543210", AuthValidation.normalizeIndianMobile("9876543210"))
        assertEquals("+919876543210", AuthValidation.normalizeIndianMobile("+91 98765 43210"))
        assertEquals("+919876543210", AuthValidation.normalizeIndianMobile("09876543210"))
    }

    @Test
    fun passwordStrength() {
        assertTrue(AuthValidation.isStrongPassword("scam1234"))
        assertFalse(AuthValidation.isStrongPassword("short1"))      // < 8
        assertFalse(AuthValidation.isStrongPassword("onlyletters"))  // no digit
        assertFalse(AuthValidation.isStrongPassword("12345678"))     // no letter
    }

    @Test
    fun invalidMobile_rejected() {
        assertNull(AuthValidation.normalizeIndianMobile("12345"))
        assertNull(AuthValidation.normalizeIndianMobile("5876543210")) // Indian mobiles start 6-9
        assertNull(AuthValidation.normalizeIndianMobile("98765432101"))
    }
}
