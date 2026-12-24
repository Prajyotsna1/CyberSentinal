package com.example.scamcallmonitor.screening

import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch
import kotlin.concurrent.thread

class RulesTest {
    private val example = "+16505550123"
    private val armed = Rules(true, true, mapOf(example to Rule.BLOCK))

    @Test fun noWildcardsShortCodesOrInternationalGuessing() {
        assertEquals(example, internationalNumber("+1 650-555-0123"))
        listOf("112", "+112", "6505550123", "+0000000000", "++16505550123", "+1*6505550123",
            "+16505550123;1", "+16505550123,9", "+16505550123#", "+1234567890123456",
            "+16505550123\n", "+1650555012x").forEach { assertNull(it, internationalNumber(it)) }
    }

    @Test fun requiresAllChecksAndAnExactBlock() {
        assertTrue(armed.reject(example, true, true))
        assertFalse(armed.reject(example, false, true))
        assertFalse(armed.reject(example, true, false))
        assertFalse(armed.off().reject(example, true, true))
        assertFalse(armed.copy(automatic = false).reject(example, true, true))
        assertFalse(armed.reject(null, true, true))
        assertFalse(armed.reject("+916505550123", true, true))
        assertFalse(armed.reject("+16505550124", true, true))
        assertFalse(armed.edit(example, example, Rule.ALLOW).reject(example, true, true))
    }

    @Test fun changeOrDeleteCannotOverwriteAnotherRule() {
        val other = "+16505550124"
        val two = armed.edit(null, other, Rule.ALLOW)
        assertThrows(IllegalArgumentException::class.java) { two.edit(example, other, Rule.BLOCK) }
        assertThrows(IllegalArgumentException::class.java) { two.edit(null, other, Rule.BLOCK) }
        assertFalse(two.remove(example).reject(example, true, true))
        val changed = armed.edit(example, other, Rule.BLOCK)
        assertTrue(changed.reject(other, true, true))
        assertFalse(changed.reject(example, true, true))
    }

    @Test fun oldConsentDoesNotSurviveAnUpgrade() {
        assertEquals(armed, Rules.decode(armed.encode(40), 40))
        assertEquals(armed.off(), Rules.decode(armed.encode(39), 40))
        assertThrows(Exception::class.java) { Rules.decode(byteArrayOf(1), 40) }
    }

    @Test fun allowWinsInEitherOrder() {
        for ((a,b) in listOf("BLOCK" to "ALLOW", "ALLOW" to "BLOCK")) {
            val json = """{"version":40,"enabled":true,"automatic":true,"rules":[["$example","$a"],["$example","$b"]]}"""
            assertFalse(Rules.decode(json.toByteArray(), 40).reject(example, true, true))
        }
    }

    @Test fun timeoutOrStaleResultCanOnlyAllow() {
        for (time in listOf(1500L, 1501L, 5000L)) {
            val responses = mutableListOf<Boolean>()
            val reply = ScreeningReply(1500, { time }, responses::add)
            reply.finish(true)
            reply.finish(false)
            assertEquals(listOf(false), responses)
        }
        val responses = mutableListOf<Boolean>()
        val reply = ScreeningReply(1500, { 100 }, responses::add)
        reply.finish(false)
        reply.finish(true)
        assertEquals(listOf(false), responses)
    }

    @Test fun concurrentWatchdogAndLookupRespondExactlyOnce() {
        repeat(50) {
            val start = CountDownLatch(1)
            val responses = java.util.Collections.synchronizedList(mutableListOf<Boolean>())
            val reply = ScreeningReply(1500, { 100 }, responses::add)
            val workers = listOf(true, false).map { block -> thread { start.await(); reply.finish(block) } }
            start.countDown()
            workers.forEach { it.join() }
            assertEquals(1, responses.size)
        }
    }
}
