package com.example.scamcallmonitor.pilot

import java.io.File
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.Signature
import java.util.Base64
import org.junit.Assert.*
import org.junit.Test

class TrialGrantTest {
    @Test fun signedScopeIsSingleInvitationBuildAndLifetime() {
        val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val apk = File.createTempFile("trial", ".apk")
        try {
            apk.writeText("approved")
            fun digest(value: String) = MessageDigest.getInstance("SHA-256")
                .digest(value.toByteArray()).joinToString("") { "%02x".format(it) }
            val code = "A" + "a".repeat(32)
            fun header(expires: Long): String {
                val body = "pilot-webrtc-49|shadow|A|en|earpiece|${digest("approved")}|1000|$expires|${digest(code)}"
                val signature = Signature.getInstance("SHA256withRSA").run {
                    initSign(pair.private)
                    update(body.toByteArray())
                    sign()
                }
                return body + "." + Base64.getEncoder().encodeToString(signature)
            }
            val valid = header(301000)
            fun read(token: String, invite: String = code, now: Long = 1100) =
                TrialGrant.verify(token, pair.public, invite, apk.path, now, 100)
            val grant = requireNotNull(read(valid))
            assertEquals(TrialMode.SHADOW, grant.mode)
            assertTrue(grant.actor && grant.current(1100, 110))
            assertFalse(grant.current(301000, 110))
            assertFalse(grant.current(1100, 300000))
            assertNull(read(valid, now = 999))
            assertNull(read(valid, now = 301000))
            assertNull(read(header(301001)))
            assertNull(read(valid.replace("shadow", "disconnect")))
            assertNull(read(valid, "B" + "b".repeat(32)))
            assertNull(read("garbage"))
            apk.appendText("altered")
            assertNull(read(valid))
        } finally { apk.delete() }
    }
}
