package com.example.scamcallmonitor.media

import android.app.Activity
import android.content.Intent
import android.view.View
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.StateRestorationTester
import com.example.scamcallmonitor.createCheckerRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityOptionsCompat
import com.example.scamcallmonitor.ui.*
import com.example.scamcallmonitor.ui.help.help
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class ScreenshotFlowTest {
    @get:Rule val ui = createCheckerRule()
    private val s = AppStrings.EN
    private val copy = MediaStrings(s)
    private var launched = 0
    private var selectedLanguage: String? = null
    private var help = false
    private val owner = object : ActivityResultRegistryOwner {
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>,
                                        input: I, options: ActivityOptionsCompat?) {
                assertEquals(MediaActivity::class.java.name, (input as Intent).component?.className)
                assertNull(input.data)
                assertNull(input.clipData)
                selectedLanguage = input.getStringExtra("language")
                launched = requestCode
            }
        }
    }

    private fun render(): StateRestorationTester {
        val restoration = StateRestorationTester(ui)
        restoration.setContent {
            SaffronTheme {
                CompositionLocalProvider(LocalStrings provides s, LocalActivityResultRegistryOwner provides owner) {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        ScamCheckCard(onHelp = { help = true })
                    }
                }
            }
        }
        return restoration
    }

    private fun tap(label: String) = ui.onNodeWithText(label).performScrollTo()
        .assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()

    private fun result(code: Int, facts: IntArray? = null, amount: Long = 0) = ui.runOnIdle {
        assertNotEquals(0, launched)
        owner.activityResultRegistry.dispatchResult(launched, code, Intent().putExtra(MediaActivity.FACTS, facts)
            .putExtra(MediaActivity.AMOUNT, amount))
    }

    @Test fun linkedScreenshotConflictOnlyAppearsAfterConfirmationAndClearsOnUndo() {
        render()
        ui.onNode(hasSetTextAction()).performTextInput("upi://pay?pa=demo@invalid&am=2000")
        tap(s.checkButton)
        ui.waitUntil(5000) { ui.onAllNodesWithText(s.check.add).fetchSemanticsNodes().isNotEmpty() }
        tap(s.check.add)
        tap(copy.pick)
        result(Activity.RESULT_OK, MediaText.confirmed("Invoice amount"), 20001)
        ui.onNodeWithText(s.amountConflict).assertDoesNotExist()
        tap(s.check.confirm)
        ui.onNodeWithText(s.amountConflict).performScrollTo().assertIsDisplayed()
        tap(s.payment.receive)
        ui.onNodeWithText(s.payment.stop).assertExists()
        ui.onNodeWithText(s.amountConflict).assertExists()
        tap(s.check.undo)
        ui.onNodeWithText(s.amountConflict).assertDoesNotExist()
        ui.onNodeWithText("₹2,000.00").assertExists()
    }

    @Test fun m02_noPackInvalidImageAndCancelDoNotClaimAReview() {
        render()
        tap(copy.pick)
        result(Activity.RESULT_CANCELED)
        ui.onNode(hasSetTextAction()).assertExists()
        tap(copy.pick)
        result(MediaActivity.MISSING)
        ui.onNodeWithText(copy.missing).assertExists()
        ui.onNodeWithText(copy.source).assertDoesNotExist()
        tap(s.payment.newCheck)
        tap(copy.pick)
        result(MediaActivity.FAILED)
        ui.onNodeWithText(s.check.unable).assertExists()
        ui.onNodeWithText(copy.failed).assertExists()
        tap(s.help.title)
        assertTrue(help)
    }

    @Test fun m02_discardAfterRotationAndIgnoreAStaleConfirmation() {
        val restoration = render()
        tap(copy.pick)
        restoration.emulateSavedInstanceStateRestore()
        result(Activity.RESULT_OK, MediaText.confirmed("Enter your PIN to receive a refund"))
        ui.onNodeWithText(s.check.interrupted).assertExists()
        ui.onNodeWithText(s.check.danger).assertDoesNotExist()
    }

    @Test fun missingPackOffersLocalSetupWithoutLosingTheOriginalWarning() {
        render()
        ui.onNode(hasSetTextAction()).performTextInput("Tell me your OTP immediately.")
        tap(s.checkButton)
        ui.waitUntil(5000) { ui.onAllNodesWithText(s.check.add).fetchSemanticsNodes().isNotEmpty() }
        tap(s.check.add)
        tap(copy.pick)
        result(MediaActivity.MISSING)
        ui.onNodeWithText(s.check.danger).assertExists()
        ui.waitUntil(5000) { ui.onAllNodes(hasText(copy.import) and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        tap(copy.import)
        result(Activity.RESULT_CANCELED)
        ui.onNodeWithText(copy.missing).assertExists()
        ui.waitUntil(5000) { ui.onAllNodes(hasText(copy.import) and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        tap(copy.import)
        result(Activity.RESULT_OK)
        ui.onNodeWithText(copy.installed).assertExists()
        ui.onNodeWithText(copy.missing).assertDoesNotExist()
        ui.onNodeWithText(s.check.danger).assertExists()
        tap(copy.pick)
        result(MediaActivity.FAILED)
        tap(com.example.scamcallmonitor.ui.history.SummaryStrings(s).retry)
        ui.onNode(hasSetTextAction()).assertExists()
        tap(s.cancel)
        ui.onNodeWithText(s.check.danger).assertExists()
        ui.onNodeWithText(s.check.undo).assertDoesNotExist()
    }

    @Test fun m03_screenshotOnlyAffectsTheExistingCheckAfterLinkAndUndoRecomputes() {
        render()
        ui.onNode(hasSetTextAction()).performTextInput("Your account will be blocked.")
        tap(s.checkButton)
        ui.waitUntil(5000) { ui.onAllNodesWithText(s.check.add).fetchSemanticsNodes().isNotEmpty() }
        tap(s.check.add)
        tap(copy.pick)
        result(Activity.RESULT_CANCELED)
        tap(copy.pick)
        result(Activity.RESULT_OK, MediaText.confirmed("Tell me your OTP."))
        ui.onNodeWithText(s.check.danger).assertDoesNotExist()
        tap(s.check.confirm)
        ui.onNodeWithText(s.check.danger).assertExists()
        assertTrue(ui.onAllNodesWithText(copy.source, substring = true).fetchSemanticsNodes().isNotEmpty())
        tap(s.check.undo)
        ui.onNodeWithText(s.check.danger).assertDoesNotExist()
        ui.onNodeWithText(copy.source, substring = true).assertDoesNotExist()
    }

    @Test fun m03_largeLocalizedReviewRequiresATapAndHidesDigits() {
        var language by mutableStateOf(s)
        lateinit var focus: FocusManager
        lateinit var host: View
        val confirmations = mutableListOf<String>()
        var cancels = 0
        ui.setContent {
            focus = LocalFocusManager.current
            host = LocalView.current
            SaffronTheme {
                CompositionLocalProvider(LocalStrings provides language, LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                    Column(Modifier.width(320.dp)) {
                        key(language) {
                            MediaScreen(ScreenshotDraft("Tell me your OTP.", 12, 64), false, { cancels++ }) { text, _ ->
                                confirmations.add(text)
                            }
                        }
                    }
                }
            }
        }
        for ((index, strings) in listOf(s, AppStrings.HI, AppStrings.MR, AppStrings.HINGLISH).withIndex()) {
            ui.runOnIdle { language = strings }
            val field = ui.onNode(hasSetTextAction())
            field.performScrollTo().performTextReplacement("Never tell anyone your OTP 784301.")
            ui.finishEditing(focus, host)
            ui.onNodeWithText("784301", substring = true, useUnmergedTree = true).assertDoesNotExist()
            ui.runOnIdle { assertEquals(index, confirmations.size) }
            val confirm = MediaStrings(strings).confirm
            ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(confirm))
            tap(confirm)
            ui.runOnIdle {
                assertEquals("One confirmation per tap", index + 1, confirmations.size)
                assertEquals("Never tell anyone your OTP ••••••.", confirmations[index])
            }
            // Cancel is pinned outside the list and must be visible without scrolling.
            ui.onNodeWithText(strings.cancel).assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
            ui.runOnIdle { assertEquals(index + 1, cancels) }
        }
    }

    @Test fun m02_audioCancelAndMissingOrUnsupportedPacksKeepManualHelp() {
        render()
        tap(copy.audioPick)
        tap("English")
        result(Activity.RESULT_CANCELED)
        ui.onNode(hasSetTextAction()).assertExists()
        tap("Hinglish")
        assertEquals("hi-Latn", selectedLanguage)
        result(Activity.RESULT_CANCELED)
        tap("English")
        result(MediaActivity.MISSING)
        ui.onNodeWithText(copy.speechMissing).assertExists()
        ui.onNodeWithText(copy.audioSource).assertDoesNotExist()
        tap(s.payment.newCheck)
        tap(copy.audioPick)
        tap("मराठी")
        result(MediaActivity.FAILED)
        ui.onNodeWithText(copy.audioFailed).assertExists()
        tap(s.help.title)
        assertTrue(help)
    }
}
