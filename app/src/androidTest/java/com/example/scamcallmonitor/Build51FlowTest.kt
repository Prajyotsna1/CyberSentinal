package com.example.scamcallmonitor

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.example.scamcallmonitor.detection.check.Exposure
import com.example.scamcallmonitor.ui.*
import com.example.scamcallmonitor.ui.help.help
import org.junit.Rule
import org.junit.Test

class Build51FlowTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    @org.junit.Before fun enterApp() = ui.skipTourIfPresent()
    private val s get() = AppLanguageState.strings(ui.activity)
    private fun tap(text: String) = ui.onNodeWithText(text).performScrollTo().performClick()
    private fun checkMessage(input: String, label: String) {
        ui.onNode(hasSetTextAction()).performScrollTo().performTextInput(input)
        tap(s.checkButton)
        ui.waitUntil(8000) { ui.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun homeShowsLocalProtectionAndManualHelp() {
        ui.onNodeWithText(s.localized("Messages and UPI ready", "मैसेज और UPI तैयार",
            "संदेश आणि UPI तयार", "Message aur UPI taiyaar"), substring = true).assertIsDisplayed()
        ui.onNodeWithText(s.help.title).assertIsDisplayed()
        ui.onNodeWithText(s.navHistory).assertIsDisplayed()
        ui.onNodeWithText(s.statusIdle).assertDoesNotExist()
    }

    @Test fun reportedCredentialOpensOnlyTheChosenRecoveryAndClearsItAfterClose() {
        checkMessage("I already shared my OTP.", s.openRecovery)
        ui.onNodeWithText(s.checkVerdictSafe).assertDoesNotExist()
        ui.onNodeWithText(s.recoveryQuestion(setOf(Exposure.SECRET))).assertExists()
        ui.onNodeWithText(s.help.secure).assertDoesNotExist()
        tap(s.openRecovery)
        ui.onNodeWithText(s.help.secure).assertExists()
        ui.onNodeWithText(s.help.dial).assertDoesNotExist()
        ui.onNodeWithContentDescription(s.close).performClick()
        ui.onAllNodesWithText(s.help.title).onFirst().performScrollTo().performClick()
        ui.onNodeWithText(s.help.loss).assertIsDisplayed()
        ui.onNodeWithText(s.help.secure).assertDoesNotExist()
    }

    @Test fun separateDemandPreservesWarningAndOffersMoneyRecovery() {
        checkMessage("I already paid. Now tell me your PIN immediately.", s.openRecovery)
        ui.onNodeWithText(s.check.danger).assertExists()
        tap(s.openRecovery)
        ui.onNodeWithText(s.help.dial).assertExists()
        ui.onNodeWithText(s.help.bank).assertExists()
        ui.onNodeWithText(s.help.secure).assertDoesNotExist()
    }

    @Test fun ordinarySharingAndUnvisitedLinksAreDistinctFromExposures() {
        checkMessage("I sent the meeting notes. https://example.invalid/meeting", s.linkUnchecked)
        ui.onNodeWithText(s.openRecovery).assertDoesNotExist()
        ui.onNodeWithText("example.invalid", substring = true).assertDoesNotExist()
        tap(s.payment.newCheck)
        ui.onNodeWithText(s.linkUnchecked).assertDoesNotExist()
    }
}
