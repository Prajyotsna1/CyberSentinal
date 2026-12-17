package com.example.scamcallmonitor.cloud

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthValidationTest {

    @Test
    fun gmail_accepted() {
        assertTrue(AuthRepository.isGmail("prajyotsna01@gmail.com"))
        assertTrue(AuthRepository.isGmail("  First.Last+tag@Gmail.com "))
        assertTrue(AuthRepository.isGmail("someone@googlemail.com"))
    }

    @Test
    fun nonGmail_rejected() {
        assertFalse(AuthRepository.isGmail("user@yahoo.com"))
        assertFalse(AuthRepository.isGmail("user@college.edu"))
        assertFalse(AuthRepository.isGmail("user@gmail.com.evil.in"))
        assertFalse(AuthRepository.isGmail("@gmail.com"))
        assertFalse(AuthRepository.isGmail(""))
    }

    @Test
    fun indianMobile_normalized() {
        assertEquals("+919876543210", AuthRepository.normalizeIndianMobile("9876543210"))
        assertEquals("+919876543210", AuthRepository.normalizeIndianMobile("+91 98765 43210"))
        assertEquals("+919876543210", AuthRepository.normalizeIndianMobile("09876543210"))
    }

    @Test
    fun passwordStrength() {
        assertTrue(AuthRepository.isStrongPassword("scam1234"))
        assertFalse(AuthRepository.isStrongPassword("short1"))      // < 8
        assertFalse(AuthRepository.isStrongPassword("onlyletters"))  // no digit
        assertFalse(AuthRepository.isStrongPassword("12345678"))     // no letter
    }

    @Test
    fun invalidMobile_rejected() {
        assertNull(AuthRepository.normalizeIndianMobile("12345"))
        assertNull(AuthRepository.normalizeIndianMobile("5876543210")) // Indian mobiles start 6-9
        assertNull(AuthRepository.normalizeIndianMobile("98765432101"))
    }
}
