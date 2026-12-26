package com.example.scamcallmonitor.phone

import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.example.scamcallmonitor.CyberSentinelApp
import com.example.scamcallmonitor.state.PhoneStateSource
import com.example.scamcallmonitor.state.TestMonitor
import com.example.scamcallmonitor.ui.*
import com.example.scamcallmonitor.ui.help.callHelp
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class PhoneFlowTest {
    @get:Rule val ui = createComposeRule()
    private val s = AppStrings.EN
    private val copy = PhoneStrings(s)
    private fun tap(text: String) = ui.onNodeWithText(text).performScrollTo().performClick()

    @Test fun dialPadUsesExternalReviewOnlyAfterTapAndHandlesMissingApp() {
        var intent: Intent? = null
        ui.setContent {
            SaffronTheme {
                CompositionLocalProvider(LocalStrings provides s) {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        PhoneScreen(copy) { intent = it; false }
                    }
                }
            }
        }
        ui.onNodeWithText(copy.open).assertIsNotEnabled()
        tap("+")
        tap("5")
        tap("3")
        tap(s.delete)
        tap("1")
        assertNull(intent)
        tap(copy.open)
        assertEquals(Intent.ACTION_DIAL, intent?.action)
        assertEquals("tel", intent?.data?.scheme)
        assertEquals("+51", intent?.data?.schemeSpecificPart)
        ui.onNodeWithText(copy.unavailable).assertExists()
        tap(copy.outgoing)
        tap("SIM 2")
        ui.onNodeWithText(" · SIM 2 · ", substring = true).assertExists()
        ui.mainClock.advanceTimeBy(1_500)
        tap(copy.hold)
        tap(copy.resume)
        tap(copy.end)
        ui.mainClock.advanceTimeBy(800)
        ui.onNodeWithText(copy.open).assertIsNotEnabled()
    }

    @Test fun twoCallsAndManualHelpKeepControlsAvailable() {
        val source = PhoneStateSource(InstrumentationRegistry.getInstrumentation().targetContext)
        val monitor = TestMonitor(source, false, {})
        ui.setContent {
            SaffronTheme { CompositionLocalProvider(LocalStrings provides s) { CyberSentinelApp(monitor) } }
        }
        ui.onNodeWithText(s.navSystem).performClick()
        tap(copy.title)
        tap(copy.incoming)
        tap(copy.answer)
        tap(copy.mute)
        tap(copy.speaker)
        tap(copy.dialPad)
        tap("#")
        ui.onNodeWithText(copy.tone + " · 1").assertExists()
        tap(copy.waiting)
        tap(copy.answer)
        ui.onNodeWithText(copy.resume).assertExists()
        tap(copy.resume)
        tap(s.callHelp.title)
        ui.onAllNodesWithText(s.callHelp.note).assertCountEquals(2)
        ui.onNodeWithContentDescription(s.close).performClick()
        ui.onNodeWithText(copy.hold).assertExists()
        ui.onNodeWithText(s.close).performClick()
        tap(copy.title)
        ui.onNodeWithText(copy.hold).assertDoesNotExist()
        tap(copy.incoming)
        tap(copy.timeout)
        tap(copy.decline)
        ui.mainClock.advanceTimeBy(10_500)
        ui.onNodeWithText(copy.failed).assertExists()
    }
}
