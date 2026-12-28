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

class GatewayDashboardTest {
    @get:Rule val ui = createComposeRule()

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
    }
}
