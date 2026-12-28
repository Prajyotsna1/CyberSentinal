package com.example.scamcallmonitor

import android.Manifest
import android.content.pm.PackageManager
import android.net.TrafficStats
import android.os.Process
import android.view.View
import android.view.WindowManager.LayoutParams.FLAG_SECURE
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.example.scamcallmonitor.ui.*
import com.example.scamcallmonitor.ui.help.help
import com.example.scamcallmonitor.ui.settings.DataStrings
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class Build54PrivacyTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    @org.junit.Before fun enterApp() = ui.skipTourIfPresent()

    private fun secure() {
        ui.waitForIdle()
        ui.activityRule.scenario.onActivity { activity ->
            val window = activity.window
            assertNotEquals(0, window.attributes.flags and FLAG_SECURE)
            assertEquals(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS, window.decorView.importantForAutofill)
            assertEquals(View.IMPORTANT_FOR_CONTENT_CAPTURE_NO_EXCLUDE_DESCENDANTS, window.decorView.importantForContentCapture)
        }
    }

    @Test fun protectedAcrossTabsAndRecreationAndDropsUnsubmittedText() {
        val s = AppLanguageState.strings(ui.activity)
        secure()
        ui.onNode(hasSetTextAction()).performScrollTo().performTextInput("B54DraftCanary672913")
        for (label in listOf(s.navHistory, s.navTips, s.navSystem, s.navHome)) {
            ui.onNode(hasText(label) and hasClickAction() and SemanticsMatcher.expectValue(
                SemanticsProperties.Role, Role.Tab)).assertIsDisplayed().performClick().assertIsSelected()
            secure()
            if (label == s.navSystem) {
                ui.onNodeWithText(DataStrings(s).unsaved).performScrollTo().assertIsDisplayed()
                ui.activityRule.scenario.recreate()
                secure()
            }
        }
        ui.onNode(hasSetTextAction()).assert(SemanticsMatcher.expectValue(
            SemanticsProperties.EditableText, androidx.compose.ui.text.AnnotatedString("")))
        ui.onNodeWithText("B54DraftCanary", substring = true).assertDoesNotExist()
    }

    @Test fun offlineHelpAndPaymentDoNotSendOrReceiveBytes() {
        val ctx = ui.activity
        val offline = ctx.checkSelfPermission(Manifest.permission.INTERNET) == PackageManager.PERMISSION_DENIED
        if (BuildConfig.FLAVOR == "standard" || (BuildConfig.FLAVOR == "connected" &&
                !ctx.packageName.endsWith(".sandbox"))) assertTrue(offline)
        val uid = Process.myUid()
        val sent = TrafficStats.getUidTxBytes(uid)
        val received = TrafficStats.getUidRxBytes(uid)
        val s = AppLanguageState.strings(ctx)
        ui.onNodeWithText(s.help.title).performScrollTo().performClick()
        ui.onNodeWithText(s.help.loss).performScrollTo().performClick()
        ui.onNodeWithText(s.help.dial).performScrollTo().assertIsDisplayed()
        ui.onNodeWithContentDescription(s.close).performClick()
        ui.onNode(hasSetTextAction()).performScrollTo().performTextInput("upi://pay?pa=b54privacy@invalid&am=123.45")
        ui.onNodeWithText(s.checkButton).performScrollTo().performClick()
        ui.waitUntil(8000) { ui.onAllNodesWithText(s.payment.receive).fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText(s.payment.receive).performScrollTo().performClick()
        ui.onNodeWithText(s.payment.stop).performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("b54privacy", substring = true).assertDoesNotExist()
        ui.onNodeWithText(s.payment.newCheck).performScrollTo().performClick()
        ui.onNodeWithText("₹123.45").assertDoesNotExist()
        assertTrue("UID traffic counters unavailable", sent >= 0 && received >= 0)
        assertEquals(sent, TrafficStats.getUidTxBytes(uid))
        assertEquals(received, TrafficStats.getUidRxBytes(uid))
    }
}
