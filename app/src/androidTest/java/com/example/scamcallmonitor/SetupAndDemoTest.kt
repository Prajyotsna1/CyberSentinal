package com.example.scamcallmonitor

import android.app.NotificationManager
import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.example.scamcallmonitor.state.CallStateSource
import com.example.scamcallmonitor.state.TestMonitor
import com.example.scamcallmonitor.state.UiMonitorState
import com.example.scamcallmonitor.ui.AppStrings
import com.example.scamcallmonitor.ui.check
import com.example.scamcallmonitor.ui.DemoScripts
import com.example.scamcallmonitor.ui.LocalStrings
import com.example.scamcallmonitor.ui.SaffronTheme
import com.example.scamcallmonitor.ui.help.help
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class SetupAndDemoTest {
    @get:Rule val ui = createComposeRule()
    private val s = AppStrings.EN
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private var listener: ((Boolean) -> Unit)? = null
    private var granted = false
    private var consent = false
    private val phone = object : CallStateSource {
        override val supported = true
        override val permissionGranted get() = granted
        override fun observe(onCall: (Boolean) -> Unit): () -> Unit {
            listener = onCall
            return { listener = null }
        }
    }
    private val monitor = TestMonitor(phone, false, { consent = it }).apply { resume() }

    private fun dashboard() {
        ui.setContent {
            SaffronTheme {
                CompositionLocalProvider(LocalStrings provides s) { CyberSentinelApp(monitor) }
            }
        }
    }

    private fun tap(text: String) = ui.onNodeWithText(text).performScrollTo().performClick()

    @Test fun p03_systemOnlyRequestsAccessForSetupAndNeverPromisesAudio() {
        dashboard()
        ui.onNodeWithText(s.navSystem).performClick()
        ui.onNodeWithText(s.help.off).assertIsDisplayed()
        ui.onNodeWithText(s.help.allow).assertDoesNotExist()
        tap(s.help.enable)
        assertTrue(consent)
        ui.onNodeWithText(s.help.missing).assertExists()
        ui.onNodeWithText(s.help.allow).assertExists()
        ui.runOnIdle {
            granted = true
            monitor.refresh()
        }
        ui.onNodeWithText(s.help.setup).assertIsDisplayed()
        ui.onNodeWithText(s.help.granted).assertExists()
        tap(s.help.stop)
        ui.onNodeWithText(s.help.off).assertIsDisplayed()
        assertFalse(consent)
        assertNull(listener)
        ui.onNodeWithText(s.navHome).performClick()
        ui.onNodeWithText(s.checkTitle).assertIsDisplayed()
    }

    @Test fun b03_playbackStaysLocalAndCannotResumeIntoAnotherCall() {
        val history = ScamCallApplication.instance.history.state.value.rows
        val notifications = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val before = notifications.activeNotifications.map { it.id }
        granted = true
        monitor.setConsent(true)
        dashboard()
        tap(s.demoTitle)
        tap(s.demoCourierTitle)
        ui.onNodeWithText(s.endDemo).assertExists()
        ui.onNodeWithText(s.hangUp).assertDoesNotExist()
        ui.mainClock.advanceTimeBy(12_500)
        ui.runOnIdle { assertTrue(monitor.demo.state.value.isScamDetected) }
        ui.runOnIdle { checkNotNull(listener)(true) }
        ui.onNodeWithText(s.endDemo).assertDoesNotExist()
        ui.onNodeWithText(s.demoTitle).assertDoesNotExist()
        ui.onNodeWithText(s.checkTitle).assertExists()
        ui.runOnIdle { checkNotNull(listener)(false) }
        ui.mainClock.advanceTimeBy(10_000)
        assertEquals(UiMonitorState(), monitor.demo.state.value)
        tap(s.demoTitle)
        tap(s.demoKycTitle)
        tap(s.endDemo)
        ui.runOnIdle { checkNotNull(listener)(true) }
        assertEquals(UiMonitorState(), monitor.demo.state.value)
        assertEquals(before, notifications.activeNotifications.map { it.id })
        assertEquals(history, ScamCallApplication.instance.history.state.value.rows)
    }

    @Test fun b03_noTelecomOrLiveAlertEntryPointsInPreview() {
        val names = listOf("services.call.InCallDetectionService", "services.call.ScamCallActionReceiver",
            "services.call.CallHangUp", "services.monitor.LiveCallMonitorService",
            "detection.OtpCallTrapReceiver", "alerts.ScamAlertNotificationManager",
            "ai.GeminiSpeechEngine", "services.shell.ShellService")
        names.forEach { name ->
            assertThrows(ClassNotFoundException::class.java) {
                context.classLoader.loadClass("com.example.scamcallmonitor." + name)
            }
        }
    }

    @Test fun b03_d08_clearKeepsDemoClockAndAdviceStartsFresh() {
        dashboard()
        tap(s.demoTitle)
        tap(s.demoCourierTitle)
        ui.mainClock.advanceTimeBy(9_200)
        ui.onNodeWithText(s.check.caution).assertExists()
        tap(s.clear)
        ui.runOnIdle {
            val frame = monitor.demo.state.value
            assertTrue(frame.isSimulation)
            assertTrue(frame.transcriptHistory.isEmpty())
            assertTrue(frame.elapsedSeconds >= 9)
        }
        ui.mainClock.advanceTimeBy(3_000)
        ui.onNodeWithText(s.check.danger).assertExists()
        ui.onNodeWithText(s.checkTitle).assertDoesNotExist()
        tap(s.endDemo)
        tap(s.demoTitle)
        tap(DemoScripts(s).advice)
        ui.mainClock.advanceTimeBy(10_000)
        ui.onNodeWithText(s.checkVerdictSafe).assertExists()
        ui.onNodeWithText(s.check.danger).assertDoesNotExist()
        ui.onNodeWithText(s.check.caution).assertDoesNotExist()
        tap(s.endDemo)
        ui.onNodeWithText(s.checkTitle).assertExists()
    }
}
