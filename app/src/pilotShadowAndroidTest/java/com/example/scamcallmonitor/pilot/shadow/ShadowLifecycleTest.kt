package com.example.scamcallmonitor.pilot.shadow

import android.os.Bundle
import android.os.Process
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.test.platform.app.InstrumentationRegistry
import com.example.scamcallmonitor.MainActivity
import com.example.scamcallmonitor.skipTourIfPresent
import com.example.scamcallmonitor.pilot.PilotStrings
import com.example.scamcallmonitor.ui.AppLanguageState
import org.junit.Rule
import org.junit.Test

class ShadowLifecycleTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    @org.junit.Before fun enterApp() = ui.skipTourIfPresent()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val strings = AppLanguageState.strings(instrumentation.targetContext)
    private val copy = ShadowStrings(strings)
    private val s = PilotStrings(strings)

    private fun tap(text: String) = ui.onNodeWithText(text).performScrollTo().performClick()

    private fun fresh() {
        ui.onNodeWithText(copy.outcome).assertDoesNotExist()
        ui.onNodeWithText(copy.endNow).assertDoesNotExist()
        ui.onNodeWithText(copy.arm).assertDoesNotExist()
        ui.onNode(hasText(strings.navSystem) and hasClickAction()).performClick()
        tap(copy.title)
        ui.onNodeWithText(copy.learn).assertExists()
    }

    @Test fun interruptionDropsArmAndNeverRestoresCountdown() {
        fresh()
        val scenario = ui.activityRule.scenario
        val action = InstrumentationRegistry.getArguments().getString("shadowInterrupt")
        if (action == "restart") return
        tap(copy.learn)
        tap(copy.enable)
        tap(s.agree)
        tap(copy.arm)
        tap(s.transfer)
        ui.waitUntil(15_000) {
            ui.onAllNodesWithText(copy.countdown(10)).fetchSemanticsNodes().isNotEmpty()
        }
        when (action) {
            "death", "screen" -> {
                // Only the disposable emulator host script initiates these two exercises.
                check(android.os.Build.HARDWARE in setOf("ranchu", "goldfish"))
                instrumentation.sendStatus(0, Bundle().apply { putString("stream", "Visible shadow countdown\n") })
                if (action == "death") {
                    Process.killProcess(Process.myPid())
                    error("Expected process termination")
                }
                ui.waitUntil(12_000) { scenario.state != Lifecycle.State.RESUMED }
                ui.waitUntil(15_000) { scenario.state == Lifecycle.State.RESUMED }
            }
            "recreate" -> scenario.recreate()
            else -> {
                scenario.moveToState(Lifecycle.State.CREATED)
                scenario.moveToState(Lifecycle.State.RESUMED)
            }
        }
        fresh()
    }
}
