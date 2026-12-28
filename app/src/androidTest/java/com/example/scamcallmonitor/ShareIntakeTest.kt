package com.example.scamcallmonitor

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Parcel
import android.view.View
import android.view.WindowManager.LayoutParams.FLAG_SECURE
import android.text.SpannableString
import android.text.style.URLSpan
import androidx.compose.ui.test.*
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.example.scamcallmonitor.detection.check.Limitation
import com.example.scamcallmonitor.ui.AppLanguageState
import com.example.scamcallmonitor.ui.check
import com.example.scamcallmonitor.ui.help.help
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class ShareIntakeTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    @org.junit.Before fun enterApp() = ui.skipTourIfPresent()

    private fun message(text: CharSequence) = Intent(Intent.ACTION_SEND)
        .setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)

    private fun send(input: String) {
        ui.activityRule.scenario.onActivity { activity ->
            activity.startActivity(message(input).setClass(activity, MainActivity::class.java))
        }
    }

    private fun awaitLabel(label: String) {
        ui.waitUntil(5000) { ui.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun u02_exactLimitNoStreamsNoMarkupNoMixedSenders() {
        val max = "a".repeat(20_000)
        assertEquals(max, SharedInput.from(message(max)).text)
        assertEquals(Limitation.TOO_LONG, SharedInput.from(message(max + "b")).limitation)
        val url = "https://example.invalid/fixture"
        val spanned = SpannableString("message").apply { setSpan(URLSpan(url), 0, length, 0) }
        assertEquals("message", SharedInput.from(message(spanned)).text)
        val valid = message("one").apply { clipData = ClipData.newPlainText(null, "one") }
        assertEquals("one", SharedInput.from(valid).text)
        for (bad in listOf(
            message(" "), message("hello").setType("text/html"),
            message("one").setAction(Intent.ACTION_SEND_MULTIPLE),
            message("one").putExtra(Intent.EXTRA_STREAM, Uri.parse("content://example.invalid/fixture")),
            message("one").apply { clipData = ClipData.newPlainText(null, "another") },
            valid.apply { clipData!!.addItem(ClipData.Item("two")) }
        )) {
            assertEquals(Limitation.UNSUPPORTED, SharedInput.from(bad).limitation)
            assertNull(SharedInput.from(bad).text)
        }
    }

    @Test fun newShareClearsPreviousCheckEvenFromSystemAndCannotReplayOnRecreation() {
        val s = AppLanguageState.strings(ui.activity)
        ui.onNodeWithText(s.navSystem).performClick()
        send("upi://pay?pa=sample@bank&am=2000")
        awaitLabel("₹2,000.00")
        send("Your account will be blocked unless you tell me the OTP 123456")
        awaitLabel(s.check.danger)
        ui.onNodeWithText("₹2,000.00").assertDoesNotExist()
        ui.onNodeWithText("123456", substring = true).assertDoesNotExist()
        assertNull(ui.activity.intent.extras)
        send("Never tell anyone your OTP.")
        awaitLabel(s.checkVerdictSafe)
        ui.onNodeWithText(s.check.danger).assertDoesNotExist()
        ui.activityRule.scenario.recreate()
        ui.onNode(hasSetTextAction()).assertExists()
        ui.onNodeWithText(s.checkVerdictSafe).assertDoesNotExist()
    }

    @Test fun u02_unusableSharesShowAManualPathAndKeepUrlsInert() {
        val s = AppLanguageState.strings(ui.activity)
        send("https://example.invalid/urgent/send/otp")
        awaitLabel(s.check.unable)
        ui.onNodeWithText("example.invalid", substring = true).assertDoesNotExist()
        ui.onNodeWithText(s.checkVerdictSafe).assertDoesNotExist()
        send("x".repeat(20_001))
        awaitLabel(s.payment.tooLong)
        send(" ")
        awaitLabel(s.check.unsupported)
        ui.onAllNodesWithText(s.help.title).onLast().performScrollTo().performClick()
        ui.onNodeWithText(s.help.loss).assertExists()
    }

    @Test fun paymentInASharedMessageDoesNotOverrideAnIndependentDemand() {
        val s = AppLanguageState.strings(ui.activity)
        val link = "upi://pay?pa=fixture@bank&am=75.25"
        val demand = "Enter your UPI PIN to receive money."
        send("$link\n$demand")
        awaitLabel(s.check.pin)
        ui.onNodeWithText("₹75.25").assertExists()
        ui.onNodeWithText("fixture@bank", substring = true).assertDoesNotExist()
        ui.onNodeWithText(s.payment.receive).performScrollTo().performClick()
        ui.onNodeWithText(s.payment.stop).assertExists()
        ui.onNodeWithText(s.payment.pay).performScrollTo().performClick()
        ui.onNodeWithText(s.check.pin).assertExists()
        send("$demand\n$link&am=2")
        awaitLabel(s.payment.invalid)
        ui.onNodeWithText(s.check.pin).assertExists()
        ui.onNodeWithText("₹75.25").assertDoesNotExist()
        ui.onNodeWithText(s.payment.receive).assertDoesNotExist()
    }

    @Test fun recreationDropsTheUnsubmittedDraft() {
        ui.onNode(hasSetTextAction()).performTextInput("synthetic private draft")
        ui.activityRule.scenario.recreate()
        ui.onNode(hasSetTextAction()).assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("")))
    }

    @Test fun p01_privateWindowsAndSavedStateExcludeDraftsAndIncomingShares() {
        val s = AppLanguageState.strings(ui.activity)
        val marker = "private-canary-784301"
        fun checkPrivateState() {
            ui.waitForIdle()
            ui.activityRule.scenario.onActivity { activity ->
                val window = activity.window
                assertTrue(window.attributes.flags and FLAG_SECURE != 0)
                assertEquals(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS, window.decorView.importantForAutofill)
                assertEquals(View.IMPORTANT_FOR_CONTENT_CAPTURE_NO_EXCLUDE_DESCENDANTS, window.decorView.importantForContentCapture)
                val state = Bundle()
                InstrumentationRegistry.getInstrumentation().callActivityOnSaveInstanceState(activity, state)
                val parcel = Parcel.obtain()
                try {
                    parcel.writeBundle(state)
                    val raw = parcel.marshall().toString(Charsets.ISO_8859_1).replace("\u0000", "")
                    assertFalse(raw.contains(marker))
                    assertFalse(raw.contains("784301"))
                } finally {
                    parcel.recycle()
                }
            }
        }
        ui.onNode(hasSetTextAction()).performTextInput(marker)
        checkPrivateState()
        ui.activityRule.scenario.recreate()
        send("Your account will be blocked. Tell me your OTP $marker")
        awaitLabel(s.check.danger)
        checkPrivateState()
        ui.activityRule.scenario.recreate()
        ui.onNodeWithText(s.navHistory).performClick()
        checkPrivateState()
    }
}
