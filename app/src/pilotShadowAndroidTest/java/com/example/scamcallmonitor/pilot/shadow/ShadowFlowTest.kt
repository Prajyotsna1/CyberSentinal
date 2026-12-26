package com.example.scamcallmonitor.pilot.shadow

import android.os.SystemClock
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.example.scamcallmonitor.CyberSentinelApp
import com.example.scamcallmonitor.ScamCallApplication
import com.example.scamcallmonitor.pilot.*
import com.example.scamcallmonitor.state.PhoneStateSource
import com.example.scamcallmonitor.state.TestMonitor
import com.example.scamcallmonitor.ui.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class ShadowFlowTest {
    @get:Rule val ui = createComposeRule()
    private val language = AppStrings.EN
    private val s = PilotStrings(language)
    private val copy = ShadowStrings(language)
    private fun tap(text: String) = ui.onNodeWithText(text).performScrollTo().performClick()
    private fun await(text: String) = ui.waitUntil(18_000) {
        ui.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    }
    private fun open() {
        val source = PhoneStateSource(InstrumentationRegistry.getInstrumentation().targetContext)
        val monitor = TestMonitor(source, false, {})
        ui.setContent {
            SaffronTheme { CompositionLocalProvider(LocalStrings provides language) { CyberSentinelApp(monitor) } }
        }
        ui.onNodeWithText(language.navSystem).performClick()
        tap(copy.title)
    }
    private fun arm() {
        ui.onNodeWithText(copy.arm).assertDoesNotExist()
        tap(copy.learn)
        tap(copy.enable)
        tap(s.agree)
        ui.onNodeWithText(s.transfer).assertDoesNotExist()
        tap(copy.arm)
    }
    private fun warn() {
        arm()
        tap(s.transfer)
        await(copy.countdown(10))
        ui.onNodeWithText(s.keep).assertIsDisplayed()
        ui.onNodeWithText(copy.endNow).assertIsDisplayed()
    }

    @Test fun actualPlaybackAndVisibleCountdownRecordOnlyAWouldEnd() {
        val history = ScamCallApplication.instance.history.state.value.rows
        open()
        arm()
        val start = SystemClock.elapsedRealtime()
        tap(s.transfer)
        await(copy.countdown(10))
        ui.onNodeWithText(copy.countdown(10)).assertIsDisplayed()
        // Keep advancing Compose frames while the policy uses elapsed time.
        // Synchronizing the entire semantics tree on every frame can starve
        // visibility checks on a busy emulator. Cancellation must still fail.
        val terminal = hasText(copy.outcome) or hasText(copy.cancelled) or hasText(s.stopped) or hasText(s.ended)
        var nextCheck = 0L
        ui.waitUntil(18_000) {
            val now = SystemClock.elapsedRealtime()
            if (now < nextCheck) return@waitUntil false
            nextCheck = now + 200
            ui.onAllNodes(terminal).fetchSemanticsNodes().isNotEmpty()
        }
        ui.onNodeWithText(copy.outcome).assertIsDisplayed()
        assertTrue(SystemClock.elapsedRealtime() - start >= 10_000)
        ui.onNodeWithText(s.ended).assertDoesNotExist()
        ui.onNodeWithText(copy.arm).assertDoesNotExist()
        tap(s.end)
        tap(s.again)
        ui.onNodeWithText(copy.learn).assertExists()
        assertEquals(history, ScamCallApplication.instance.history.state.value.rows)
    }

    @Test fun keepIsFinalButManualEndStillWorksAndNextCallStartsOff() {
        open()
        warn()
        tap(s.keep)
        ui.onNodeWithText(copy.kept).assertExists()
        ui.onNodeWithText(copy.arm).assertDoesNotExist()
        tap(s.end)
        tap(s.again)
        warn()
        tap(copy.endNow)
        ui.onNodeWithText(s.ended).assertExists()
        ui.onNodeWithText(copy.outcome).assertDoesNotExist()
    }

    @Test fun protectiveAdviceAndDeclineHaveNoCountdown() {
        open()
        tap(copy.learn)
        tap(copy.enable)
        tap(s.decline)
        ui.onNodeWithText(s.stopped).assertExists()
        tap(s.end)
        tap(s.again)
        arm()
        tap(s.advice)
        await(copy.cancelled)
        ui.onNodeWithText(copy.endNow).assertDoesNotExist()
        ui.onNodeWithText(copy.outcome).assertDoesNotExist()
        tap(s.end)
        ui.onNodeWithText(s.ended).assertExists()
    }

    @Test fun interruptionAndRollbackLeaveTheCallUnderManualControl() {
        open()
        for (label in listOf(s.stop, s.withdraw, s.route, copy.revoke)) {
            warn()
            tap(label)
            await(if (label == copy.revoke) copy.cancelled else s.stopped)
            ui.onNodeWithText(copy.outcome).assertDoesNotExist()
            ui.onNodeWithText(copy.endNow).assertDoesNotExist()
            tap(s.end)
            tap(s.again)
        }
    }

    @Test fun clippedControlsNeverAcknowledgeAPresentation() {
        val visibility = mutableListOf<Boolean>()
        ui.setContent {
            SaffronTheme {
                Column(Modifier.height(100.dp).verticalScroll(rememberScrollState())) {
                    ShadowNotice(copy, s, ShadowView(Phase.WAITING_FOR_DISPLAY), { visibility.add(it) }, {}, {}, {})
                }
            }
        }
        ui.mainClock.advanceTimeBy(600)
        ui.runOnIdle {
            assertTrue(visibility.isNotEmpty())
            assertFalse(visibility.any { it })
        }
    }

    @Test fun allLanguagesExposeReasonTimerAndControlsAtDoubleFontSize() {
        val selected = mutableStateOf(language)
        val actions = mutableListOf<String>()
        ui.setContent {
            SaffronTheme {
                CompositionLocalProvider(LocalStrings provides selected.value,
                    LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                    Column(Modifier.width(320.dp).verticalScroll(rememberScrollState())) {
                        ShadowNotice(ShadowStrings(selected.value), PilotStrings(selected.value),
                            ShadowView(Phase.COUNTING, 10), {}, { actions += "keep" },
                            { actions += "end" }, { actions += "stop" })
                    }
                }
            }
        }
        for (lang in listOf(language, AppStrings.HI, AppStrings.MR, AppStrings.HINGLISH)) {
            ui.runOnIdle { selected.value = lang }
            val labels = ShadowStrings(lang)
            val texts = PilotStrings(lang)
            ui.onNodeWithText(texts.warning, substring = true)
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Assertive))
                .performScrollTo().assertIsDisplayed()
            ui.onNodeWithText(labels.countdown(10))
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
                .performScrollTo().assertIsDisplayed()
            for (label in listOf(texts.keep, labels.endNow, texts.stop)) {
                ui.onNodeWithText(label).performScrollTo().assertIsDisplayed().assertHasClickAction().performClick()
            }
            ui.runOnIdle {
                assertEquals(listOf("keep", "end", "stop"), actions)
                actions.clear()
            }
        }
    }
}
