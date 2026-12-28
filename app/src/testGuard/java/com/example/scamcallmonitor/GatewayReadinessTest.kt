package com.example.scamcallmonitor

import com.example.scamcallmonitor.gateway.*
import com.example.scamcallmonitor.media.SpeechModel
import com.example.scamcallmonitor.screening.Rule
import com.example.scamcallmonitor.screening.Rules
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class GatewayReadinessTest {
    private val active = Connection("https://voice.example.org", "a".repeat(64), "+12025550111", true)
    private val ready = GatewayReadiness(true, true, true, SpeechModel.Tiny, true)

    @Test fun exemptDestinationsAndBlockedGatewayCannotStartSpeech() {
        val target = "+12025550112"
        val blocked = Rules(true, true, mapOf(active.number to Rule.BLOCK))
        assertFalse(blocked.permitAnalysis(active.number))
        assertTrue(blocked.off().permitAnalysis(active.number))
        val exempt = Rules(entries = mapOf(target to Rule.ALLOW))
        assertTrue(exempt.permitAnalysis(active.number))
        assertFalse(exempt.permitAnalysis(active.number, target))
        assertFalse(exempt.permitAnalysis(target))
    }

    @Test fun localFailuresStopBeforeNetwork() {
        for (state in listOf(ready.copy(paired = false), ready.copy(phone = false), ready.copy(alerts = false),
            ready.copy(phonePermissions = false), ready.copy(model = null), ready.copy(model = SpeechModel.Base),
            ready.copy(rulesPermit = false))) {
            var probed = false
            assertThrows(IllegalStateException::class.java) {
                runBlocking { verifyCallback(active, { state }) { probed = true; active } }
            }
            assertFalse(probed)
        }
    }

    @Test fun remoteFailureChangedPairOrDisabledCallbackNeverAdvances() {
        assertThrows(IOException::class.java) {
            runBlocking { verifyCallback(active, { ready }) { throw IOException("offline") } }
        }
        for (server in listOf(Connection(active.origin, "b".repeat(64), active.number, true),
            Connection(active.origin, "a".repeat(64), "+12025550112", true),
            Connection(active.origin, "a".repeat(64), active.number, false))) {
            assertThrows(IllegalStateException::class.java) {
                runBlocking { verifyCallback(active, { ready }) { server } }
            }
        }
    }

    @Test fun rechecksAfterServerReplyAndBeforeCallback() {
        for (second in listOf(ready, ready.copy(phone = false), ready.copy(model = null))) {
            var checks = 0
            var calls = 0
            val result = runCatching {
                runBlocking {
                    verifyCallback(active, { if (++checks == 1) ready else second }) { active }
                    calls++
                }
            }
            assertEquals(2, checks)
            assertEquals(second.ready, result.isSuccess)
            assertEquals(if (second.ready) 1 else 0, calls)
        }
    }
}
