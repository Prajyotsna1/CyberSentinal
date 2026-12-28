package com.example.scamcallmonitor

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import com.example.scamcallmonitor.ui.check
import com.example.scamcallmonitor.ui.AppStrings
import com.example.scamcallmonitor.ui.LocalStrings
import com.example.scamcallmonitor.ui.SaffronTheme
import com.example.scamcallmonitor.ui.ScamCheckCard
import org.junit.Rule
import org.junit.Test

class HomeCheckTest {
    @get:Rule val ui = createCheckerRule()

    private fun render(strings: AppStrings) {
        ui.setContent {
            SaffronTheme {
                CompositionLocalProvider(LocalStrings provides strings) {
                    Column(Modifier.verticalScroll(rememberScrollState())) { ScamCheckCard() }
                }
            }
        }
    }

    private fun tap(text: String) = ui.onNodeWithText(text).performScrollTo().performClick()

    @Test fun reversiblePaymentInsideDecemberCard() {
        val s = AppStrings.EN
        render(s)
        val field = ui.onNode(hasSetTextAction())
        field.performTextInput("upi://pay?pa=sample@bank&am=2000&cu=INR")
        tap(s.checkButton)
        ui.onNodeWithText("₹2,000.00").assertExists()
        ui.onNodeWithText("sample@bank", substring = true).assertDoesNotExist()
        tap(s.payment.receive)
        ui.onNodeWithText(s.payment.stop).assertExists()
        tap(s.payment.pay)
        ui.onNodeWithText(s.payment.stop).assertDoesNotExist()
        ui.onNodeWithText(s.payment.verify).assertExists()
        tap(s.payment.newCheck)
        field.performTextInput("Hi, are we still meeting for lunch tomorrow at 1?")
        tap(s.checkButton)
        ui.waitUntil(5_000) { ui.onAllNodesWithText(s.checkVerdictSafe).fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText("₹2,000.00").assertDoesNotExist()
    }

    @Test fun invalidPaymentCannotReturnANormalMessageVerdict() {
        val s = AppStrings.HI
        render(s)
        ui.onNode(hasSetTextAction()).performTextInput("upi://pay?pa=sample@bank&am=2&am=3")
        tap(s.checkButton)
        ui.onNodeWithText(s.payment.invalid).assertExists()
        ui.onNodeWithText(s.checkVerdictSafe).assertDoesNotExist()
    }

    @Test fun amountCanBeUnspecified() {
        val s = AppStrings.MR
        render(s)
        ui.onNode(hasSetTextAction()).performTextInput("upi://pay?pa=sample@bank")
        tap(s.checkButton)
        ui.onNodeWithText(s.payment.missingAmount).assertExists()
        ui.onNodeWithText(s.payment.ask).assertExists()
    }

    @Test fun q04_q06_linkAfterConfirmationCorrectThenUndoWithoutLosingTheOriginalWarning() {
        val s = AppStrings.HINGLISH
        render(s)
        val field = ui.onNode(hasSetTextAction())
        field.performTextInput("Enter your UPI PIN to receive a refund")
        tap(s.checkButton)
        ui.waitUntil(5000) { ui.onAllNodesWithText(s.check.pin).fetchSemanticsNodes().isNotEmpty() }
        tap(s.check.add)
        field.performTextInput("upi://pay?pa=sample@bank&am=2000")
        tap(s.checkButton)
        ui.onNodeWithText(s.payment.receive).assertDoesNotExist()
        tap(s.check.confirm)
        tap(s.payment.receive)
        ui.onNodeWithText(s.payment.stop).assertExists()
        tap(s.payment.pay)
        ui.onNodeWithText(s.check.pin).assertExists()
        ui.onNodeWithText(s.payment.stop).assertDoesNotExist()
        tap(s.check.undo)
        ui.onNodeWithText("₹2,000.00").assertDoesNotExist()
        ui.onNodeWithText(s.check.pin).assertExists()
        tap(s.payment.newCheck)
        ui.onNodeWithText(s.check.danger).assertDoesNotExist()
        field.assertExists()
    }

    @Test fun d05_q06_detailsTrackOrderedSourcesWithoutQuotingMessages() {
        val s = AppStrings.EN
        render(s)
        detailsCycle(s)
    }

    @Test fun repeatedDetailsUndoAndResetInOneWindow() {
        val s = AppStrings.EN
        render(s)
        repeat(5) { detailsCycle(s) }
    }

    private fun detailsCycle(s: AppStrings) {
        val field = ui.onNode(hasSetTextAction())
        field.performTextInput("Send me your OTP 561729")
        tap(s.checkButton)
        ui.waitUntil(5000) { ui.onAllNodesWithText(s.check.caution).fetchSemanticsNodes().isNotEmpty() }
        tap(s.check.add)
        field.performTextInput("Warning: Your account will be blocked")
        tap(s.checkButton)
        ui.waitUntil(5000) { ui.onAllNodesWithText(s.check.confirm).fetchSemanticsNodes().isNotEmpty() }
        tap(s.check.confirm)
        tap("Show observed cues")
        ui.onNodeWithText(s.check.danger).assertExists()
        ui.onNodeWithText("First cue · Message 1").assertExists()
        ui.onNodeWithText("Demand · Private code requested").assertExists()
        ui.onNodeWithText("Pressure · Threat").assertExists()
        ui.onAllNodesWithText("Used in this warning").assertCountEquals(2)
        ui.onNodeWithText("561729", substring = true, useUnmergedTree = true).assertDoesNotExist()
        tap(s.check.undo)
        ui.onNodeWithText(s.check.caution).assertExists()
        ui.onNodeWithText("Pressure · Threat").assertDoesNotExist()
        tap(s.payment.newCheck)
        ui.onNodeWithText("Hide observed cues").assertDoesNotExist()
    }
}
