package com.example.scamcallmonitor

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.scamcallmonitor.gateway.*
import com.example.scamcallmonitor.media.SpeechModel
import com.example.scamcallmonitor.ui.*
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.assertTrue

class GatewayDashboardTest {
    @get:Rule val ui = createComposeRule()

    @Test fun manualCheckUpdatesAndClears() {
        ui.setContent {
            SaffronTheme {
                CompositionLocalProvider(LocalStrings provides AppStrings.EN) {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        com.example.scamcallmonitor.phone.InCallCheck()
                    }
                }
            }
        }
        fun tap(text: String) = ui.onNodeWithText(text).performScrollTo().performClick()
        fun expect(text: String) = ui.waitUntil(5000) {
            ui.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        tap("Check caller’s words")
        tap("Asked for OTP")
        expect("Caution")
        tap("Urgent")
        expect("Danger")
        tap("Close and clear")
        tap("Check caller’s words")
        ui.onNodeWithText("Danger", substring = true).assertDoesNotExist()
        ui.onNode(hasSetTextAction()).performTextInput("Share your screen 123456")
        expect("Decline the request")
        ui.onNodeWithText("123456", substring = true).assertDoesNotExist()
    }

    @Test fun homeOffersDialPadAndSetupWithoutGrantingAccess() {
        var opened = false
        ui.setContent {
            SaffronTheme {
                CompositionLocalProvider(LocalStrings provides AppStrings.EN) {
                    Column(Modifier.width(320.dp).verticalScroll(rememberScrollState())) {
                        ProtectionDashboard { opened = true }
                    }
                }
            }
        }
        ui.onNodeWithText("No speech analysis", substring = true).performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("Dial pad").performScrollTo().assertIsDisplayed().assertHasClickAction()
        ui.onNodeWithText("Call setup").performScrollTo().performClick()
        ui.runOnIdle { assertTrue(opened) }
    }

    @Test fun gatewayExplainsEveryLocalBlockerAtLargeFontScale() {
        var state by mutableStateOf(GatewayReadiness(false, false, false, null, false))
        ui.setContent {
            SaffronTheme {
                CompositionLocalProvider(LocalStrings provides AppStrings.EN,
                    LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                    Column(Modifier.width(320.dp).verticalScroll(rememberScrollState())) {
                        GatewayChecklist(state, false)
                    }
                }
            }
        }
        for (line in listOf("Connect a gateway", "Choose Guard", "Enable call alerts", "Install Tiny",
                "Review gateway number rules", "Speech checks unavailable")) {
            ui.onNodeWithText(line, substring = true).performScrollTo().assertIsDisplayed()
        }
        ui.runOnIdle { state = GatewayReadiness(true, true, true, SpeechModel.Base, true) }
        ui.onNodeWithText("Replace Base", substring = true).performScrollTo().assertIsDisplayed()
        ui.runOnIdle { state = state.copy(model = SpeechModel.Tiny) }
        ui.onNodeWithText("Speech checks unavailable", substring = true).assertDoesNotExist()
        ui.onNodeWithText("Tiny · Ready").performScrollTo().assertIsDisplayed()
        ui.runOnIdle { state = state.copy(phonePermissions = false) }
        ui.onNodeWithText("Allow phone controls", substring = true).performScrollTo().assertIsDisplayed()
    }
}
