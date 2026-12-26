package com.example.scamcallmonitor

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.KeyguardManager
import android.content.ComponentName
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.telecom.Call
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.example.scamcallmonitor.phone.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Only scripts/test-phone-telecom.py provisions these disposable emulator lines. */
class ModemTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val phone get() = requireNotNull(PhoneService.bound.value)
    private val rows get() = PhoneService.bound.value?.book?.calls?.value.orEmpty()
    private val fixture = PhoneAccountHandle(ComponentName(context.packageName + ".test", "fixture.TestLine"), "fixture")
    private fun main(block: () -> Unit) = instrumentation.runOnMainSync(block)
    private fun await(step: String, vararg required: Long, ready: () -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + 15000
        while (!ready()) {
            val snapshot = rows
            val phases = snapshot.map { it.id to it.state.phase }
            for (id in required) {
                if (snapshot.none { it.id == id }) fail("Lost line $id at $step, remaining $phases")
            }
            if (SystemClock.elapsedRealtime() > deadline) fail("Timed out at $step, lines $phases")
            Thread.sleep(80)
        }
    }
    private fun notification() = context.getSystemService(NotificationManager::class.java).activeNotifications
        .firstOrNull { it.id == PhoneService.NOTICE }?.notification

    @Suppress("DEPRECATION")
    private fun Notification.send(key: String) = requireNotNull(extras.getParcelable<PendingIntent>(key)).send()

    /** Extra simulator-only call. No sleeps between confirmed transitions and no local End. */
    private fun stress(marker: java.io.File) {
        marker.writeText("stress")
        await("stress incoming") { rows.singleOrNull()?.state?.phase == Phase.RINGING }
        val id = rows.single().id
        lateinit var line: Call
        main {
            val incoming = rows.single()
            line = requireNotNull(phone.book.current(incoming))
            assertNotEquals(fixture, requireNotNull(line.details.accountHandle))
            assertTrue(phone.book.tap(incoming, Control.ANSWER))
        }
        fun toggle(control: Control, step: String) {
            await(step, id) { rows.singleOrNull()?.permits(control) == true }
            main {
                val row = rows.single()
                assertEquals(id, row.id)
                assertSame(line, phone.book.current(row))
                assertTrue(phone.book.tap(row, control))
            }
        }
        repeat(20) { cycle ->
            toggle(Control.HOLD, "stress active $cycle")
            toggle(Control.RESUME, "stress held $cycle")
        }
        toggle(Control.HOLD, "stress final active")
        await("stress final hold", id) { rows.singleOrNull()?.state?.phase == Phase.HELD }
        val held = rows.single()
        marker.writeText("remote-end")
        await("remote end while held") { rows.isEmpty() && notification() == null }
        main { assertEquals(Call.STATE_DISCONNECTED, line.details.state) }
        // Keep this stale control for the next call.
        marker.writeText("replacement")
        await("replacement") { rows.singleOrNull()?.state?.phase == Phase.RINGING }
        val incoming = rows.single()
        lateinit var replacement: Call
        main {
            replacement = requireNotNull(phone.book.current(incoming))
            assertNotSame(line, replacement)
            assertEquals(line.details.handle, replacement.details.handle)
            assertTrue(phone.book.tap(incoming, Control.ANSWER))
        }
        // Telecom can publish ACTIVE before its separate hold-capability update.
        // A new capability invalidates the previous CallView, even on the same call.
        await("replacement active with controls", incoming.id) {
            rows.singleOrNull()?.permits(Control.HOLD) == true
        }
        main {
            val active = rows.single()
            assertSame(replacement, phone.book.current(active))
            assertFalse(phone.book.tap(held, Control.END))
            assertTrue(phone.book.tap(active, Control.END))
        }
        await("replacement removed") { rows.isEmpty() && notification() == null }
    }

    private fun conference(marker: java.io.File) {
        // Target only the disconnected AndroidTest provider. No tel URI or system account.
        val manager = context.getSystemService(TelecomManager::class.java)
        check(manager.getPhoneAccount(fixture)?.isEnabled == true)
        manager.placeCall(Uri.parse("sip:outgoing@fixture.invalid"), Bundle().apply {
            putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, fixture)
        })
        await("outgoing fixture") { rows.singleOrNull()?.state?.phase == Phase.ACTIVE }
        val outgoing = rows.single().id
        marker.writeText("conference")
        await("conference line") { rows.size == 2 && rows.any { it.state.phase == Phase.RINGING } }
        main { assertTrue(phone.book.tap(rows.single { it.state.phase == Phase.RINGING }, Control.ANSWER)) }
        await("conference active") { rows.any { it.id != outgoing && it.state.phase == Phase.ACTIVE } &&
            rows.any { it.id == outgoing && it.state.phase == Phase.HELD } }
        main {
            val first = requireNotNull(phone.book.current(rows.single { it.id == outgoing }))
            val second = requireNotNull(phone.book.current(rows.single { it.id != outgoing }))
            check(second.conferenceableCalls.any { it === first })
            second.conference(first)
        }
        await("two participants") { rows.count { it.state.participant && it.state.canSeparate } == 2 }
        main {
            val participant = rows.single { it.id == outgoing }
            assertFalse(participant.permits(Control.HOLD))
            requireNotNull(phone.book.current(participant)).splitFromConference()
        }
        await("split") { rows.size == 2 && rows.none { it.state.participant } }
        main { rows.toList().forEach { assertTrue(phone.book.tap(it, Control.END)) } }
        await("conference removed") { rows.isEmpty() && notification() == null }
    }

    @Test fun waitingRecoveryAndStaleControls() {
        val args = InstrumentationRegistry.getArguments()
        assumeTrue(args.getString("modem") == "yes")
        val fixtureFirst = args.getString("firstLine", "gsm") == "fixture"
        check(Build.HARDWARE in setOf("goldfish", "ranchu") && context.ownsPhone())
        val marker = context.cacheDir.resolve("modem-stage")
        try {
            marker.writeText("incoming")
            await("ringing") { rows.singleOrNull()?.state?.phase == Phase.RINGING && notification()?.actions?.size == 2 }
            val notice = requireNotNull(notification())
            assertNotNull(notice.fullScreenIntent)
            val address = if (fixtureFirst) "waiting@fixture.invalid" else "5550101"
            assertFalse(notice.extras.getCharSequence(Notification.EXTRA_TITLE).toString().contains(address))
            val first = rows.single()
            lateinit var firstCall: Call
            main {
                firstCall = requireNotNull(phone.book.current(first))
                val account = requireNotNull(firstCall.details.accountHandle)
                assertEquals("Unexpected first line provider", fixtureFirst, account == fixture)
            }
            notice.send(Notification.EXTRA_ANSWER_INTENT)
            await("answer", first.id) { rows.singleOrNull()?.state?.phase == Phase.ACTIVE && notification()?.actions?.size == 1 }
            val oldEnd = requireNotNull(notification()).actions.single().actionIntent
            ActivityScenario.launch(InCallActivity::class.java).use { activity ->
                activity.recreate()
                activity.onActivity { assertEquals(first.id, rows.single().id) }
                main { phone.setMuted(true) }
                await("mute") { phone.muted.value }
                main { phone.setMuted(false) }
                await("unmute") { !phone.muted.value }
                await("hold available", first.id) { rows.singleOrNull()?.permits(Control.HOLD) == true }
                val original = rows.single()
                main {
                    assertFalse(phone.book.tap(first, Control.DECLINE))
                    assertTrue(phone.book.tap(original, Control.HOLD))
                }
                await("hold", first.id) { rows.singleOrNull()?.state?.phase == Phase.HELD }
                main { assertTrue(phone.book.tap(rows.single(), Control.RESUME)) }
                await("resume", first.id) { rows.singleOrNull()?.state?.phase == Phase.ACTIVE }
                main { assertTrue(phone.book.tap(rows.single(), Control.TONE, '2')) }
                Thread.sleep(500)
                marker.writeText("waiting")
                await("waiting line", first.id) { rows.size == 2 && rows.any { it.state.phase == Phase.RINGING } }
                val waiting = rows.single { it.state.phase == Phase.RINGING }
                lateinit var waitingCall: Call
                main {
                    waitingCall = requireNotNull(phone.book.current(waiting))
                    assertEquals(fixture, waitingCall.details.accountHandle)
                    assertNotSame(firstCall, waitingCall)
                    assertTrue(phone.book.tap(waiting, Control.ANSWER))
                }
                fun swapped(lines: List<CallView>) = lines.size == 2 &&
                    lines.any { it.id == first.id && it.state.phase == Phase.HELD } &&
                    lines.any { it.id == waiting.id && it.state.phase == Phase.ACTIVE }
                await("swap", first.id, waiting.id) { swapped(rows) }
                runCatching { oldEnd.send() }
                Thread.sleep(400)
                main {
                    phone.recover()
                    assertTrue("Stale action changed the swap", swapped(rows))
                    assertFalse(phone.book.tap(original, Control.END))
                    val held = rows.single { it.id == first.id }
                    assertSame(firstCall, phone.book.current(held))
                    assertSame(waitingCall, phone.book.current(rows.single { it.id == waiting.id }))
                    assertTrue(phone.book.tap(held, Control.END))
                    assertFalse(phone.book.tap(held, Control.END))
                }
                await("only second line", waiting.id) { rows.singleOrNull()?.id == waiting.id }
                main { assertTrue(phone.book.tap(rows.single(), Control.END)) }
                await("all removed") { rows.isEmpty() && notification() == null }
            }
            if (args.getString("stress") == "yes") stress(marker)
            conference(marker)
            marker.writeText("lock")
            val guard = context.getSystemService(KeyguardManager::class.java)
            await("keyguard") { guard.isKeyguardLocked }
            marker.writeText("decline")
            await("fresh service") { rows.singleOrNull()?.state?.phase == Phase.RINGING && notification()?.actions?.size == 2 }
            main { assertNull(phone.book.current(first)) }
            val locked = requireNotNull(notification())
            assertFalse(locked.extras.getCharSequence(Notification.EXTRA_TITLE).toString().contains("5550103"))
            assertTrue(guard.isKeyguardLocked)
            locked.send(Notification.EXTRA_DECLINE_INTENT)
            await("decline") { rows.isEmpty() && notification() == null }
        } finally { marker.delete() }
    }
}
