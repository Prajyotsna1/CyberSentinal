package com.example.scamcallmonitor.media

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import android.view.View
import android.view.WindowInsets
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import com.example.scamcallmonitor.ui.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

// Finish the keyboard resize before scrolling the confirmation row into view.
internal fun ComposeTestRule.finishEditing(focus: FocusManager, host: View) {
    runOnIdle { focus.clearFocus() }
    waitUntil(5000) {
        runOnUiThread { host.rootWindowInsets?.isVisible(WindowInsets.Type.ime()) == false }
    }
    waitForIdle()
}

class ReviewFlowTest {
    @get:Rule val ui = createComposeRule()
    private val copy = MediaStrings(AppStrings.EN)
    private var result: Pair<String, Long?>? = null
    private lateinit var focus: FocusManager
    private lateinit var host: View

    private fun finishEditing() = ui.finishEditing(focus, host)

    private fun show(label: String): SemanticsNodeInteraction {
        ui.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(label))
        return ui.onNodeWithText(label).performScrollTo().assertIsDisplayed()
    }

    private fun open(draft: MediaDraft) {
        ui.setContent {
            host = LocalView.current
            focus = LocalFocusManager.current
            SaffronTheme {
                CompositionLocalProvider(LocalStrings provides AppStrings.EN) {
                    MediaScreen(draft, false, { error("unexpected cancellation") }) { text, amount -> result = text to amount }
                }
            }
        }
    }

    @Test fun m02_viewOriginalHinglishSpellingWithoutOverwritingEdits() {
        val original = "ओटीपी ••• शेयर मत करो"
        val mixed = "OTP ••• share मत करो"
        open(Hinglish.format(SpeechDraft(listOf(SpeechSpan(0, 250, original)))))
        ui.onNodeWithText(mixed).assertExists()
        show(copy.useOriginal).performClick()
        ui.onNodeWithText(original).assertExists()
        show(copy.useMixed).performClick()
        ui.onNodeWithText(mixed).assertExists()
        ui.onNode(hasSetTextAction()).performTextReplacement("OTP मत बताना")
        finishEditing()
        ui.onNodeWithText(copy.useOriginal).assertDoesNotExist()
        show(copy.confirm).performClick()
        assertEquals("OTP मत बताना", result?.first)
    }

    @Test fun m02_switchAllThreeSpellingsBeforeEditing() {
        val raw = "इस वीडियो में हम आप सभी को आज ए पी आई के बारे में बताने वाले हैं"
        val draft = Hinglish.format(SpeechDraft(listOf(SpeechSpan(0, 390, raw))))
        val span = draft.spans.single()
        open(draft)
        ui.onNodeWithText(span.text).assertExists()
        show(copy.useMixed).performClick()
        ui.onNodeWithText(requireNotNull(span.english)).assertExists()
        show(copy.useOriginal).performClick()
        ui.onNodeWithText(raw).assertExists()
        show(copy.useBalanced).performClick()
        ui.onNodeWithText(span.text).assertExists()
        ui.onNode(hasSetTextAction()).performTextReplacement("API की जाँच करें")
        finishEditing()
        ui.onNodeWithText(copy.useOriginal).assertDoesNotExist()
        ui.onNodeWithText(copy.useMixed).assertDoesNotExist()
        show(copy.confirm).performClick()
        assertEquals("API की जाँच करें", result?.first)
    }

    @Test fun m03_correctAmountBeforeConfirm() {
        open(ScreenshotDraft("Send money immediately.", 15, 90, "2000"))
        ui.onAllNodes(hasSetTextAction())[1].performTextReplacement("1250.25")
        finishEditing()
        ui.onNodeWithText("1250.25").assertExists()
        assertNull(result)
        show(copy.confirm).performClick()
        assertEquals(125025L, result?.second)
    }

    @Test fun m03_partialReadingWarnsBeforeManualConfirmation() {
        open(SpeechDraft(listOf(SpeechSpan(0, 250, "अपना पासवर्ड बताओ")), partialWords = true))
        show(copy.partialHint)
        ui.onNode(hasSetTextAction()).performScrollTo().performTextReplacement("अपना पासवर्ड मत बताओ")
        finishEditing()
        assertNull(result)
        show(copy.confirm).performClick()
        assertEquals("अपना पासवर्ड मत बताओ", result?.first)
    }

    @Test fun m03_speechTimestampAndCorrectedNegation() {
        open(SpeechDraft(listOf(SpeechSpan(103, 592, "Tell me your password."))))
        ui.onNodeWithText("00:01 – 00:05").assertExists()
        ui.onNode(hasSetTextAction()).performTextReplacement("Never tell anyone your password 456123.")
        finishEditing()
        ui.onNodeWithText("456123", substring = true, useUnmergedTree = true).assertDoesNotExist()
        assertNull(result)
        show(copy.confirm).performClick()
        assertEquals("Never tell anyone your password ••••••.", result?.first)
        assertNull(result?.second)
    }

    @Test fun m03_untranscribedIntervalSeparatesTheReviewedClauses() {
        open(SpeechDraft(listOf(SpeechSpan(0, 200, "Never share your OTP"),
            SpeechSpan(500, 600, "Pay a fee immediately")), 800))
        show(copy.gapHint)
        show("No transcript · 00:02 – 00:05")
        show("No transcript · 00:06 – 00:08")
        ui.onNodeWithText(AppStrings.EN.cancel).assertIsDisplayed()
        assertNull(result)
        show(copy.confirm).performClick()
        assertEquals("Never share your OTP\nPay a fee immediately", result?.first)
    }
}
