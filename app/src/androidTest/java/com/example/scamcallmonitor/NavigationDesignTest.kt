package com.example.scamcallmonitor

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.example.scamcallmonitor.ui.*
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class NavigationDesignTest {
    @get:Rule val ui = createCheckerRule()

    @Test fun draggingPreviewsTabsAndCommitsOnlyOnRelease() {
        val commits = mutableListOf<Int>()
        ui.setContent {
            SaffronTheme {
                CompositionLocalProvider(LocalStrings provides AppStrings.EN) {
                    var tab by remember { mutableIntStateOf(0) }
                    CyberBottomBar(tab, { commits += it; tab = it }, Modifier.width(360.dp).testTag("tabs"))
                }
            }
        }
        val bar = ui.onNodeWithTag("tabs")
        bar.performTouchInput {
            down(Offset(width * .16f, 30.dp.toPx()))
            moveTo(Offset(width * .62f, 30.dp.toPx()))
            cancel()
        }
        ui.onNodeWithText(AppStrings.EN.navHome).assertIsSelected()
        ui.runOnIdle { assertEquals(emptyList<Int>(), commits) }
        bar.performTouchInput {
            swipe(Offset(width * .16f, 30.dp.toPx()), Offset(width * .84f, 30.dp.toPx()), 400L)
        }
        ui.onNodeWithText(AppStrings.EN.navSystem).assertIsSelected()
        ui.onAllNodes(isSelected()).assertCountEquals(1)
        ui.runOnIdle { assertEquals(listOf(3), commits) }
    }

    @Test fun expandingAtBottomOfViewportRevealsTheFirstDemo() {
        val s = AppStrings.EN
        ui.setContent {
            SaffronTheme {
                CompositionLocalProvider(LocalStrings provides s) {
                    var open by remember { mutableStateOf(false) }
                    Column(Modifier.width(342.dp).height(310.dp).verticalScroll(rememberScrollState())) {
                        Spacer(Modifier.height(240.dp))
                        DemoMenu(open, { open = it }, DemoScripts(s)) { error("Unexpected playback") }
                    }
                }
            }
        }
        ui.onNodeWithText(s.demoTitle).performClick()
        ui.onNodeWithText(s.demoCourierTitle).assertIsDisplayed()
        ui.onNodeWithText(s.demoTitle).assertIsDisplayed().performClick()
        ui.onNodeWithText(s.demoCourierTitle).assertDoesNotExist()
    }

    @Test fun appearanceUpdatesThePaletteAndSurvivesRecomposition() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val prefs = context.getSharedPreferences("sentinel_display", android.content.Context.MODE_PRIVATE)
        val previous = prefs.getString("appearance", null)
        var instance by mutableIntStateOf(0)
        var dark = false
        try {
            ui.setContent {
                key(instance) {
                    SaffronTheme {
                        dark = CsColors.dark
                        CompositionLocalProvider(LocalStrings provides AppStrings.EN) { AppearancePicker() }
                    }
                }
            }
            for ((label, expected) in listOf("Light" to false, "Dark" to true)) {
                ui.onNodeWithText(label).performClick().assertIsSelected()
                ui.runOnIdle { assertEquals(expected, dark); instance++ }
                ui.onNodeWithText(label).assertIsSelected()
                ui.runOnIdle { assertEquals(expected, dark) }
            }
            ui.onNodeWithText("Device").performClick().assertIsSelected()
        } finally {
            ui.runOnIdle { prefs.edit().putString("appearance", previous).apply() }
        }
    }
}
