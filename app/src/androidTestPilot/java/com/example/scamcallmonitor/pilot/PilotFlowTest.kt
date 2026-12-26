package com.example.scamcallmonitor.pilot

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.example.scamcallmonitor.CyberSentinelApp
import com.example.scamcallmonitor.ScamCallApplication
import com.example.scamcallmonitor.state.PhoneStateSource
import com.example.scamcallmonitor.state.TestMonitor
import com.example.scamcallmonitor.ui.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class PilotFlowTest {
    @get:Rule val ui = createComposeRule()
    private val s = AppStrings.EN
    private val copy = PilotStrings(s)
    private fun tap(text: String) = ui.onNodeWithText(text).performScrollTo().performClick()
    private fun await(text: String) = ui.waitUntil(20_000) {
        ui.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    }

    private fun open() {
        val source = PhoneStateSource(InstrumentationRegistry.getInstrumentation().targetContext)
        val monitor = TestMonitor(source, false, {})
        ui.setContent {
            SaffronTheme { CompositionLocalProvider(LocalStrings provides s) { CyberSentinelApp(monitor) } }
        }
        ui.onNodeWithText(s.navSystem).performClick()
        tap(copy.title)
    }

    @Test fun userAndPeerCanStopIndependentlyWithoutEndingCall() {
        open()
        tap(copy.decline)
        ui.onNodeWithText(copy.stopped).assertExists()
        tap(copy.end)
        tap(copy.again)
        tap(copy.agree)
        tap(copy.transfer)
        tap(copy.withdraw)
        ui.onNodeWithText(copy.stopped).assertExists()
        ui.onNodeWithText(copy.loss(Loss.WITHDRAWN)).assertExists()
        ui.onNodeWithText(copy.transfer).assertDoesNotExist()
        tap(copy.end)
        tap(copy.again)
        tap(copy.agree)
        tap(copy.route)
        ui.onNodeWithText(copy.loss(Loss.ROUTE)).assertExists()
        ui.onNodeWithText(s.close).performClick()
        tap(copy.title)
        ui.onNodeWithText(copy.disclosure).assertExists()
    }

    @Test fun warningKeepAndAdviceOnFreshCall() {
        open()
        val before = ScamCallApplication.instance.history.state.value.rows
        val speech = InstrumentationRegistry.getArguments().getString("pilotSpeech") == "Tiny"
        if (speech) tap(copy.speech)
        tap(copy.agree)
        await(copy.transfer)
        tap(copy.transfer)
        await(s.check.danger)
        ui.onNodeWithText(copy.warning).assertExists()
        tap(copy.keep)
        ui.onNodeWithText(s.check.danger).assertDoesNotExist()
        tap(copy.stop)
        ui.onNodeWithText(copy.stopped).assertExists()
        tap(copy.end)
        tap(copy.again)
        if (speech) tap(copy.speech)
        tap(copy.agree)
        await(copy.advice)
        tap(copy.advice)
        ui.waitUntil(15_000) { ui.onAllNodes(hasText(copy.advice) and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText(copy.ready + " · " + copy.count + " 0").assertExists()
        ui.onNodeWithText(s.check.danger).assertDoesNotExist()
        tap(copy.end)
        assertEquals(before, ScamCallApplication.instance.history.state.value.rows)
    }
}
