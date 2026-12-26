package com.example.scamcallmonitor

import com.example.scamcallmonitor.gateway.*
import com.example.scamcallmonitor.phone.*
import com.example.scamcallmonitor.screening.Rule
import org.junit.Assert.*
import org.junit.Test
import java.nio.ByteBuffer

class GuardTest {
    @Test fun noActionFromAnUnknownNumberOrFailedVerification() {
        assertNull(notice(null, true, false, false))
        assertNull(notice(Rule.ALLOW, true, true, false))
        assertNull(notice(Rule.BLOCK, true, true, true))
        assertNull(notice(Rule.BLOCK, false, false, false))
        assertEquals(CallerNotice.BLOCK_MATCH, notice(Rule.BLOCK, true, false, false))
        assertEquals(CallerNotice.VERIFICATION_FAILED, notice(null, true, true, false))
    }

    @Test fun gatewayRejectsInvalidOriginsAndCredentials() {
        assertTrue(validOrigin("https://voice.example.org"))
        for (origin in listOf("http://voice.example.org", "https://user@host.com", "https://a.b/path",
                "https://a.b?url=http://other.org", "https://a.b#foo")) assertFalse(validOrigin(origin))
        assertThrows(IllegalArgumentException::class.java) {
            Connection("https://voice.example.org", "wrong", "+12025550112", false)
        }
    }

    private fun frame(side: Int, at: Int, byte: Int) =
        ByteBuffer.allocate(165).put(side.toByte()).putInt(at).put(ByteArray(160) { byte.toByte() }).array()

    @Test fun pairedAudioAlignsTracksAndChecksMuLawPolarity() {
        val reader = TelephonyAudio()
        var count = 0
        val receive = { start: Long, near: ShortArray, far: ShortArray ->
            assertEquals(0L, start)
            assertEquals(1600, near.size)
            assertTrue(near.all { it.toInt() == -32124 })
            assertTrue(far.all { it.toInt() == 32124 })
            count++
            Unit
        }
        reader.append(frame(0,0,255), 10, receive)
        repeat(5) {
            reader.append(frame(0,20+it*20,0), 30+it*20L, receive)
            reader.append(frame(1,20+it*20,128), 30+it*20L, receive)
        }
        assertEquals(1, count)
        assertEquals(1600L, reader.samples)
        assertThrows(IllegalArgumentException::class.java) { reader.append(frame(1,140,128), 150, receive) }
    }

    @Test fun unpairedSpeechMustPreventSubmissionBeforeTheNextFullWindow() {
        val reader = TelephonyAudio()
        reader.append(frame(0,0,255), 0) { _,_,_ -> fail() }
        assertFalse(reader.pendingSpeech())
        reader.append(frame(1,0,0), 10) { _,_,_ -> fail() }
        assertTrue(reader.pendingSpeech())
        reader.close()
        assertFalse(reader.pendingSpeech())
    }

    @Test fun rejectMissingChannelDuplicateBacklogOrClockStall() {
        val receive = { _: Long, _: ShortArray, _: ShortArray -> fail() }
        for (samples in listOf(listOf(frame(2,0,0)), listOf(frame(0,0,0), frame(0,0,0)),
                (0..31).map { frame(0,it*20,0) }, listOf(frame(0,0,0),frame(1,400,0)))) {
            val reader = TelephonyAudio()
            assertThrows(IllegalArgumentException::class.java) { samples.forEach { reader.append(it, 0, receive) } }
        }
        assertThrows(IllegalArgumentException::class.java) {
            val reader = TelephonyAudio()
            repeat(5) { i ->
                reader.append(frame(0,i*20,0),0,receive)
                reader.append(frame(1,i*20,0),2500,receive)
            }
        }
    }
}
