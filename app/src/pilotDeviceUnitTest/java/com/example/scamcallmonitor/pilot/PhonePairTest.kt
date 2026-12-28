package com.example.scamcallmonitor.pilot

import java.net.Inet4Address
import java.net.InetAddress
import okhttp3.tls.HeldCertificate
import org.junit.Assert.*
import org.junit.Test

class PhonePairTest {
    private fun ip(literal: String) = InetAddress.getByName(literal) as Inet4Address
    private val local = ip("192.168.20.129")

    @Test fun onlyOtherPrivateAddressesOnSameSubnet() {
        assertTrue(permitsPeer(local, 25, ip("192.168.20.201")))
        assertFalse(permitsPeer(local, 25, ip("192.168.20.90")))
        assertFalse(permitsPeer(local, 24, local))
        assertFalse(permitsPeer(local, 0, ip("10.0.0.2")))
        assertFalse(permitsPeer(local, 8, ip("192.0.2.10")))
        assertFalse(permitsPeer(local, 24, InetAddress.getByName("::1")))
    }

    @Test fun qrRejectsTamperingWithAddressAndExtraFields() {
        val cert = HeldCertificate.Builder().addSubjectAlternativeName("192.168.20.129").build()
        val value = PhoneTicket(local, 12345, ByteArray(24), cert.certificate).encode()
        assertEquals(local, PhoneTicket.parse(value).address)
        for (bad in listOf(value.replace(".129:", ".130:"), value + ":extra",
            value.replace(":12345:", ":443:"), value.replace("192.168.20.129", "127.0.0.1"),
            value.replace("192.168.20.129", "example.invalid"), "A".repeat(1201))) {
            assertTrue(runCatching { PhoneTicket.parse(bad) }.isFailure)
        }
    }
}
