package com.example.scamcallmonitor

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.example.scamcallmonitor.ui.*
import com.example.scamcallmonitor.state.PhoneStateSource
import com.example.scamcallmonitor.state.TestMonitor
import com.example.scamcallmonitor.ui.settings.TourAccess
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Existing checks that launch the real activity also run on fresh installations. */
internal fun SemanticsNodeInteractionsProvider.skipTourIfPresent() {
    if (onAllNodesWithTag("tour-skip").fetchSemanticsNodes().isNotEmpty()) {
        onNodeWithTag("tour-skip").performClick()
    }
}

class WelcomeTourTest {
    @get:Rule val ui = createCheckerRule()

    @Test fun newInstallDefaultsToDarkAndCompletesOnlyOnce() {
        val prefs = InstrumentationRegistry.getInstrumentation().targetContext
            .getSharedPreferences("sentinel_display", Context.MODE_PRIVATE)
        val appearance = prefs.getString("appearance", null)
        val done = if (prefs.contains("welcome_complete")) prefs.getBoolean("welcome_complete", false) else null
        var instance by mutableIntStateOf(0)
        var night = false
        try {
            prefs.edit().remove("welcome_complete").remove("appearance").apply()
            ui.setContent {
                key(instance) {
                    SaffronTheme {
                        night = CsColors.dark
                        CompositionLocalProvider(LocalStrings provides AppStrings.EN) {
                            FirstLaunch(access = { Text("Optional access") }) { Text("Dashboard") }
                        }
                    }
                }
            }
            ui.onNodeWithTag("tour-skip").assertIsDisplayed()
            ui.runOnIdle { assertTrue(night) }
            for (title in TourCopy(AppStrings.EN).titles.take(3)) {
                ui.onNodeWithText(title).assertExists()
                ui.onNodeWithText("Optional access").assertDoesNotExist()
                ui.onNodeWithTag("tour-next").performClick()
            }
            ui.onNodeWithText("Optional access").assertExists()
            ui.onNodeWithContentDescription(AppStrings.EN.back).performClick()
            ui.onNodeWithText("₹2,000").assertExists()
            repeat(2) { ui.onNodeWithTag("tour-next").performClick() }
            ui.onNodeWithText("Dashboard").assertIsDisplayed()
            ui.runOnIdle { instance++ }
            ui.onNodeWithTag("tour-skip").assertDoesNotExist()
            ui.onNodeWithText("Dashboard").assertIsDisplayed()
        } finally {
            ui.runOnIdle {
                val edit = prefs.edit().putString("appearance", appearance)
                if (done == null) edit.remove("welcome_complete") else edit.putBoolean("welcome_complete", done)
                edit.apply()
            }
        }
    }

    @Test fun tourIsScrollableAtDoubleTextSizeAndSkipNeverOpensSetup() {
        var open by mutableStateOf(true)
        ui.setContent {
            SaffronTheme {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f),
                    LocalStrings provides AppStrings.MR) {
                    Box(Modifier.width(320.dp)) {
                        if (open) WelcomeTour(access = { error("Skip opened setup") }) { open = false }
                        else Text("Home")
                    }
                }
            }
        }
        ui.onNodeWithTag("tour-next").assertIsDisplayed().performClick()
        ui.onNodeWithText(TourCopy(AppStrings.MR).warning).performScrollTo().assertIsDisplayed()
        ui.onNodeWithTag("tour-skip").performScrollTo().assertIsDisplayed().performClick()
        ui.onNodeWithText("Home").assertIsDisplayed()
    }

    @Test fun accessIsOptionalAndClosedUntilRequested() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val monitor = TestMonitor(PhoneStateSource(context), false, { error("Unexpected consent change") })
        var open by mutableStateOf(true)
        ui.setContent {
            SaffronTheme {
                CompositionLocalProvider(LocalStrings provides AppStrings.EN) {
                    if (open) WelcomeTour(access = { TourAccess(monitor) }) { open = false }
                    else Text("Home")
                }
            }
        }
        repeat(3) {
            ui.onNodeWithTag("tour-access").assertDoesNotExist()
            ui.onNodeWithTag("tour-next").performClick()
        }
        ui.onNodeWithTag("tour-next").assertIsDisplayed()
        ui.onNodeWithText("Choose screening app").assertDoesNotExist()
        ui.onNodeWithText("Allow call state").assertDoesNotExist()
        if (BuildConfig.FLAVOR in listOf("connected", "guard", "lab")) {
            ui.onNodeWithTag("tour-access").performScrollTo().performClick()
            ui.onNodeWithTag("tour-next").assertIsDisplayed()
            ui.onNodeWithText("Reject blocked numbers").assertDoesNotExist()
            if (BuildConfig.FLAVOR == "lab") {
                ui.onNodeWithText("Enable test setup").assertExists()
                ui.onNodeWithText("Allow call state").assertDoesNotExist()
            }
        } else ui.onNodeWithTag("tour-access").assertDoesNotExist()
        ui.onNodeWithTag("tour-next").performClick()
        ui.onNodeWithText("Home").assertIsDisplayed()
    }

    @Test fun replayCanBeDismissedAndNeverPromptsForAccess() {
        ui.setContent {
            SaffronTheme {
                CompositionLocalProvider(LocalStrings provides AppStrings.EN) { TourEntry() }
            }
        }
        ui.onNodeWithText("Replay the tour").performClick()
        ui.onNodeWithTag("tour-skip").performClick()
        ui.onNodeWithTag("tour-next").assertDoesNotExist()
        ui.onNodeWithText("Replay the tour").performClick()
        repeat(3) { ui.onNodeWithTag("tour-next").performClick() }
        ui.onNodeWithTag("tour-access").assertDoesNotExist()
        ui.onNodeWithTag("tour-next").performClick()
        ui.onNodeWithText("Replay the tour").assertIsDisplayed()
    }
}
