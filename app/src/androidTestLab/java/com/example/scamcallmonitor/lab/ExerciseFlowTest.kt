package com.example.scamcallmonitor.lab

import android.app.NotificationManager
import android.os.Bundle
import android.os.SystemClock
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.example.scamcallmonitor.CyberSentinelApp
import com.example.scamcallmonitor.ScamCallApplication
import com.example.scamcallmonitor.state.CallStateSource
import com.example.scamcallmonitor.state.TestMonitor
import com.example.scamcallmonitor.ui.*
import com.example.scamcallmonitor.ui.history.SummaryStrings
import com.example.scamcallmonitor.detection.check.Kind
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class ExerciseFlowTest {
    @get:Rule val ui = createComposeRule()
    private val s = AppStrings.EN
    private val copy = ExerciseStrings(s)
    private val monitor = TestMonitor(object : CallStateSource {
        override val supported = true
        override val permissionGranted = false
        override fun observe(onCall: (Boolean) -> Unit): () -> Unit = error("No phone observation")
    }, false, { error("No real consent change") })

    private fun tap(label: String) = ui.onNodeWithText(label).performScrollTo().performClick()
    private fun await(label: String) {
        ui.waitUntil(8000) { ui.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun dashboard() {
        ui.setContent { SaffronTheme {
            CompositionLocalProvider(LocalStrings provides s) { CyberSentinelApp(monitor) }
        } }
    }

    private fun begin(scenario: Scenario, audio: Boolean = false) {
        ui.onNodeWithText(s.navSystem).performClick()
        ui.onNodeWithText(copy.start).assertIsNotEnabled()
        tap(copy.name(scenario))
        if (audio && ui.onAllNodes(hasText(copy.audio) and isOff()).fetchSemanticsNodes().isNotEmpty()) tap(copy.audio)
        tap(copy.mine)
        ui.onNodeWithText(copy.start).assertIsNotEnabled()
        tap(copy.theirs)
        await(copy.ready)
        tap(copy.start)
    }

    @Test fun l01_l02_l05_stepThroughCallsWithoutRealEffects() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val notifications = context.getSystemService(NotificationManager::class.java)
        val before = notifications.activeNotifications.map { it.id }
        dashboard()
        val rows = ui.runOnIdle { ScamCallApplication.instance.history.state.value.rows }
        begin(Scenario.DEMAND)
        tap(copy.next)
        await(s.check.danger)
        ui.onNodeWithText(s.check.danger).assertIsDisplayed()
        tap(copy.finish)
        tap(copy.stop)
        ui.onNodeWithText(s.navHistory).performClick()
        ui.onNodeWithText("00:47 · " + s.check.danger).assertExists()
        tap(s.clear)
        begin(Scenario.ADVICE)
        tap(copy.next)
        await(s.checkVerdictSafe)
        ui.onNodeWithText(s.check.danger).assertDoesNotExist()
        tap(copy.changeRoute)
        ui.onNodeWithText(copy.route).assertExists()
        tap(copy.stop)
        begin(Scenario.MISSED)
        ui.onNodeWithText(copy.missed).assertExists()
        tap(copy.stop)
        begin(Scenario.OVERLAP)
        tap(copy.next)
        ui.onNodeWithText(copy.overlap).assertExists()
        tap(copy.stop)
        ui.onNodeWithText(s.navHistory).performClick()
        ui.onNodeWithText(copy.temporary).assertDoesNotExist()
        if (InstrumentationRegistry.getArguments().getString("exerciseLabSpeech") == "Tiny") {
            recordedPair()
        }
        assertEquals(rows, ScamCallApplication.instance.history.state.value.rows)
        assertEquals(before, notifications.activeNotifications.map { it.id })
    }

    /** Additional opt-in run on a test installation with the signed Tiny pack already imported. */
    private fun recordedPair() {
        val pack = ScamCallApplication.instance.speech.current()
        assertEquals(com.example.scamcallmonitor.media.SpeechModel.Tiny, pack)
        for (scenario in listOf(Scenario.DEMAND, Scenario.ADVICE)) {
            begin(scenario, audio = true)
            val demand = scenario == Scenario.DEMAND
            val expected = if (demand) s.check.danger else s.checkVerdictSafe
            val start = SystemClock.elapsedRealtime()
            tap(copy.next)
            await(expected)
            ui.onNodeWithText(expected).assertIsDisplayed()
            val elapsed = SystemClock.elapsedRealtime() - start
            assertTrue(elapsed <= 5000)
            ui.onNodeWithText("${copy.gaps} · 0", substring = true).assertExists()
            ui.onNodeWithText("${copy.alerts} · ${if (demand) 1 else 0}", substring = true).assertExists()
            val level = if (demand) "DANGER" else "NO_CLEAR_WARNING"
            InstrumentationRegistry.getInstrumentation().sendStatus(0, Bundle().apply {
                putString("stream", "\n${scenario.name},${pack!!.version},$level,$elapsed\n")
            })
            tap(copy.finish)
            await(copy.ended)
            tap(copy.stop)
        }
    }

    @Test fun l03_b03_fakeEndRequiresConfirmationAndRejectionKeepsTheCall() {
        dashboard()
        begin(Scenario.DEMAND)
        tap(copy.end)
        ui.onNodeWithText(copy.waiting).assertExists()
        ui.onNodeWithText(copy.ended).assertDoesNotExist()
        tap(copy.rejectEnd)
        ui.onNodeWithText(copy.dialler).assertExists()
        tap(copy.next)
        await(s.check.danger)
        tap(copy.dismiss)
        ui.onNodeWithText(s.check.danger).assertDoesNotExist()
        ui.onNodeWithText("00:31").assertExists()
        tap(copy.end)
        tap(copy.confirmEnd)
        await(copy.ended)
        ui.onNodeWithText(copy.waiting).assertDoesNotExist()
        ui.onNodeWithText(s.hangUp).assertDoesNotExist()
        tap(copy.stop)
        ui.onNodeWithText(s.navHistory).performClick()
        ui.onNodeWithText("00:31 · " + s.check.danger).assertExists()
    }

    @Test fun l02_l04_systemWithdrawalAndForegroundFaultsDiscardPendingActions() {
        dashboard()
        begin(Scenario.DEMAND)
        tap(copy.end)
        ui.onNodeWithText(s.navSystem).performClick()
        tap(copy.withdraw)
        ui.onNodeWithText(copy.problem(Interruption.WITHDRAWN)).assertExists()
        tap(copy.stop)
        ui.onNodeWithText(copy.start).assertIsNotEnabled()
        ui.onNodeWithText(copy.mine).assertIsOff()
        ui.onNodeWithText(copy.theirs).assertIsOff()
        ui.onNodeWithText(s.navHome).performClick()
        for (problem in listOf(Interruption.BRIDGE, Interruption.ALERTS, Interruption.DELAY, Interruption.GAP)) {
            begin(Scenario.ADVICE)
            tap(copy.faults)
            tap(copy.problem(problem))
            await(copy.stopped)
            ui.onNodeWithText(copy.problem(problem)).assertExists()
            ui.onNodeWithText(copy.confirmEnd).assertDoesNotExist()
            if (problem == Interruption.GAP) ui.onNodeWithText("${copy.gaps} · 1", substring = true).assertExists()
            tap(copy.stop)
        }
        ui.onNodeWithText(s.navHistory).performClick()
        ui.onNodeWithText(copy.temporary).assertDoesNotExist()
    }

    @Test fun l04_summaryOnlyAndQrRequiresExplicitSelectionAndConfirmation() {
        dashboard()
        val rows = ui.runOnIdle { ScamCallApplication.instance.history.state.value.rows }
        begin(Scenario.DRAIN)
        tap(copy.next)
        await(copy.ended)
        ui.onNodeWithText("${copy.alerts} · 0", substring = true).assertExists()
        ui.onNodeWithText(copy.dismiss).assertDoesNotExist()
        ui.onNodeWithText("00:31").assertExists()
        tap(copy.qr)
        await("₹2,000.00")
        val summary = SummaryStrings(s)
        val label = summary.label(Kind.SEND_MONEY)
        ui.onNodeWithText(s.check.confirm).assertIsNotEnabled()
        ui.onNodeWithText(s.check.money).assertDoesNotExist()
        tap(label)
        ui.onNodeWithText(s.check.money).assertDoesNotExist()
        tap(s.check.confirm)
        await(s.check.money)
        ui.onNodeWithText(summary.review).assertDoesNotExist()
        tap(s.payment.receive)
        await(s.payment.stop)
        tap(s.payment.pay)
        await(s.check.money)
        tap(s.check.undo)
        ui.onNodeWithText(s.check.money).assertDoesNotExist()
        ui.onNodeWithText(s.check.confirm).assertIsNotEnabled()
        tap(s.cancel)
        tap(copy.stop)
        assertEquals(rows, ScamCallApplication.instance.history.state.value.rows)
    }

    @Test fun l01_p03_busyObserverInterruptsAndCannotRestartAnExercise() {
        dashboard()
        begin(Scenario.DEMAND)
        tap(copy.end)
        ui.runOnIdle { monitor.demo.onCallChanged(true) }
        await(s.checkTitle)
        ui.onNodeWithText(copy.confirmEnd).assertDoesNotExist()
        ui.onNodeWithText(s.navSystem).performClick()
        ui.onNodeWithText(copy.start).assertDoesNotExist()
        ui.runOnIdle { monitor.demo.onCallChanged(false) }
        await(copy.start)
        ui.onNodeWithText(copy.start).assertIsNotEnabled()
        ui.onNodeWithText(copy.mine).assertIsOff()
        ui.onNodeWithText(s.navHistory).performClick()
        ui.onNodeWithText(copy.temporary).assertDoesNotExist()
    }
}
