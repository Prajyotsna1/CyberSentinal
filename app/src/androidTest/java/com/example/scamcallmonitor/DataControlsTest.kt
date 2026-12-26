package com.example.scamcallmonitor

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.scamcallmonitor.ui.*
import com.example.scamcallmonitor.ui.settings.DataControls
import com.example.scamcallmonitor.ui.settings.DataStrings
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class DataControlsTest {
    @get:Rule val ui = createComposeRule()

    private fun tap(label: String) = ui.onNodeWithText(label).performScrollTo()
        .assertHeightIsAtLeast(48.dp).assertIsDisplayed().performClick()

    @Test fun s03_requiresConfirmationAndHandlesRefusalWithoutTouchingTheInstall() {
        var requests = 0
        var strings by mutableStateOf(AppStrings.EN)
        ui.setContent {
            SaffronTheme {
                val density = Density(LocalDensity.current.density, 2f)
                CompositionLocalProvider(LocalStrings provides strings, LocalDensity provides density) {
                    Column(Modifier.width(320.dp).verticalScroll(rememberScrollState())) {
                        DataControls {
                            requests++
                            when (requests) {
                                1 -> false
                                2 -> throw SecurityException()
                                else -> true
                            }
                        }
                    }
                }
            }
        }
        for (s in listOf(AppStrings.HI, AppStrings.MR, AppStrings.HINGLISH, AppStrings.EN)) {
            ui.runOnIdle { strings = s }
            val copy = DataStrings(s)
            tap(copy.deleteAll)
            ui.onNodeWithText(copy.scope).assertExists()
            tap(s.cancel)
            ui.onNodeWithText(copy.confirm).assertDoesNotExist()
            assertEquals(0, requests)
        }
        val copy = DataStrings(strings)
        tap(copy.deleteAll)
        repeat(2) {
            tap(copy.confirm)
            ui.onNodeWithText(copy.failed).assertExists()
        }
        tap(copy.confirm)
        ui.onNodeWithText(copy.confirm).assertIsNotEnabled()
        assertEquals(3, requests)
    }
}
