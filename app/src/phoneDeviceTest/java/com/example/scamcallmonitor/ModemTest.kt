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
    private fun main(block: () -> Unit) = instrumentation.runOnMainSync(block)
    private fun await(step: String, ready: () -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + 15000
        while (!ready()) {
            if (SystemClock.elapsedRealtime() > deadline) fail("Timed out at $step, phases ${rows.map { it.state.phase }}")
            Thread.sleep(80)
        }
    }
    private fun notification() = context.getSystemService(NotificationManager::class.java).activeNotifications
        .firstOrNull { it.id == PhoneService.NOTICE }?.notification

    @Suppress("DEPRECATION")
    private fun Notification.send(key: String) = requireNotNull(extras.getParcelable<PendingIntent>(key)).send()

    private fun conference(marker: java.io.File) {
        // Target only the disconnected AndroidTest provider. No tel URI or system account.
        val manager = context.getSystemService(TelecomManager::class.java)
        val handle = PhoneAccountHandle(ComponentName(context.packageName + ".test", "fixture.TestLine"), "fixture")
        check(manager.getPhoneAccount(handle)?.isEnabled == true)
        manager.placeCall(Uri.parse("sip:outgoing@fixture.invalid"), Bundle().apply {
            putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, handle)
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
        assumeTrue(InstrumentationRegistry.getArguments().getString("modem") == "yes")
        check(Build.HARDWARE in setOf("goldfish", "ranchu") && context.ownsPhone())
        val marker = context.cacheDir.resolve("modem-stage")
        try {
            marker.writeText("incoming")
            await("ringing") { rows.singleOrNull()?.state?.phase == Phase.RINGING && notification()?.actions?.size == 2 }
            val notice = requireNotNull(notification())
            assertNotNull(notice.fullScreenIntent)
            assertFalse(notice.extras.getCharSequence(Notification.EXTRA_TITLE).toString().contains("5550101"))
            val first = rows.single()
            notice.send(Notification.EXTRA_ANSWER_INTENT)
            await("answer") { rows.singleOrNull()?.state?.phase == Phase.ACTIVE && notification()?.actions?.size == 1 }
            val id = rows.single().id
            val oldEnd = requireNotNull(notification()).actions.single().actionIntent
            ActivityScenario.launch(InCallActivity::class.java).use { activity ->
                activity.recreate()
                activity.onActivity { assertEquals(id, rows.single().id) }
                main { phone.setMuted(true) }
                await("mute") { phone.muted.value }
                main { phone.setMuted(false) }
                await("unmute") { !phone.muted.value }
                await("hold available") { rows.singleOrNull()?.permits(Control.HOLD) == true }
                val original = rows.single()
                main {
                    assertFalse(phone.book.tap(first, Control.DECLINE))
                    assertTrue(phone.book.tap(original, Control.HOLD))
                }
                await("hold") { rows.singleOrNull()?.state?.phase == Phase.HELD }
                main { assertTrue(phone.book.tap(rows.single(), Control.RESUME)) }
                await("resume") { rows.singleOrNull()?.state?.phase == Phase.ACTIVE }
                main { assertTrue(phone.book.tap(rows.single(), Control.TONE, '2')) }
                Thread.sleep(500)
                marker.writeText("waiting")
                await("waiting line") { rows.size == 2 && rows.any { it.state.phase == Phase.RINGING } }
                val waiting = rows.single { it.state.phase == Phase.RINGING }
                main { assertTrue(phone.book.tap(waiting, Control.ANSWER)) }
                await("swap") { rows.size == 2 && rows.any { it.state.phase == Phase.HELD } &&
                    rows.any { it.id == waiting.id && it.state.phase == Phase.ACTIVE } }
                runCatching { oldEnd.send() }
                Thread.sleep(400)
                main {
                    phone.recover()
                    assertEquals(2, rows.size)
                    assertFalse(phone.book.tap(original, Control.END))
                    val held = rows.single { it.id == first.id }
                    assertTrue(phone.book.tap(held, Control.END))
                    assertFalse(phone.book.tap(held, Control.END))
                }
                await("only second line") { rows.singleOrNull()?.id == waiting.id }
                main { assertTrue(phone.book.tap(rows.single(), Control.END)) }
                await("all removed") { rows.isEmpty() && notification() == null }
            }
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
