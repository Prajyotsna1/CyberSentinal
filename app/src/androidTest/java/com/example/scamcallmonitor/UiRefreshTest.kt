package com.example.scamcallmonitor

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.scamcallmonitor.alerts.AlertLanguage
import com.example.scamcallmonitor.detection.TextScamChecker
import com.example.scamcallmonitor.media.MediaStrings
import com.example.scamcallmonitor.media.PackControls
import com.example.scamcallmonitor.ui.*
import com.example.scamcallmonitor.ui.awareness.AwarenessContent
import com.example.scamcallmonitor.ui.awareness.TipsScreen
import org.junit.Rule
import org.junit.Test

/** Exercise the new navigation without changing preferences, choosing a file or opening an external app. */
class UiRefreshTest {
    @get:Rule val ui = createCheckerRule()
    private val s = AppStrings.EN

    private fun render(scale: Float = 1f, content: @Composable () -> Unit) {
        ui.setContent {
            SaffronTheme {
                CompositionLocalProvider(LocalStrings provides s,
                    LocalDensity provides Density(LocalDensity.current.density, scale), content = content)
            }
        }
    }

    private fun tap(label: String) {
        ui.onNodeWithText(label).performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
    }

    @Test fun compactLanguageMenuNamesAllFourOptions() {
        render { LanguageSwitch(compact = true, iconOnly = true) }
        ui.onNodeWithContentDescription("Language · English")
            .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).performClick()
        AlertLanguage.entries.forEach { language ->
            val option = ui.onNodeWithText(language.displayName).assertIsDisplayed().assertHeightIsAtLeast(48.dp)
            if (language == AlertLanguage.ENGLISH) option.assertIsSelected() else option.assertIsNotSelected()
        }
    }

    @Test fun narrowCheckerKeepsInputsAndAudioLanguagesReachable() {
        val copy = MediaStrings(s)
        render(2f) {
            Column(Modifier.width(320.dp).verticalScroll(rememberScrollState())) { ScamCheckCard() }
        }
        for (label in listOf(s.payment.pickQr, copy.pick, copy.audioPick)) {
            ui.onNodeWithText(label).performScrollTo().assertIsDisplayed().assertHasClickAction()
                .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        }
        tap(copy.audioPick)
        ui.onNodeWithText(copy.languageLabel).performScrollTo().assertIsDisplayed()
        ui.onNodeWithText("Hinglish").performScrollTo().assertIsDisplayed()
        tap(copy.audioPick)
        ui.onNodeWithText(copy.languageLabel).assertDoesNotExist()
        tap(s.checkButton)
        ui.onNode(hasSetTextAction()).assertIsFocused()
        ui.onNodeWithText(s.check.unable).assertDoesNotExist()
    }

    @Test fun oversizedPasteIsRejectedWithoutCheckingATruncatedMessage() {
        render { Column(Modifier.verticalScroll(rememberScrollState())) { ScamCheckCard() } }
        ui.onNode(hasSetTextAction()).performTextInput("x".repeat(TextScamChecker.MAX_CHARS + 1))
        ui.onNodeWithText(s.payment.tooLong).performScrollTo().assertIsDisplayed()
        ui.onNodeWithText(s.checkVerdictSafe).assertDoesNotExist()
        tap(s.payment.newCheck)
        ui.onNode(hasSetTextAction()).assert(
            SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString(""))
        )
    }

    @Test fun tipsKeepGuidesAndReportingSeparate() {
        val guide = AwarenessContent.guides(AlertLanguage.ENGLISH).first()
        render { TipsScreen { error("Practice was not selected") } }
        ui.onNodeWithText(s.tipOfDay).assertIsDisplayed()
        tap("Scam types")
        tap(guide.title)
        ui.onNodeWithText(guide.whatToDo).assertExists()
        tap(s.getHelp)
        ui.onNodeWithText(guide.whatToDo).assertDoesNotExist()
        ui.onNodeWithText(s.reportCall1930).performScrollTo().assertIsDisplayed().assertHasClickAction()
        tap("Basics")
        ui.onNodeWithText(s.tipOfDay).assertIsDisplayed()
    }

    @Test fun openingOneOfflineToolKeepsTheOtherCollapsed() {
        val copy = MediaStrings(s)
        render { Column(Modifier.verticalScroll(rememberScrollState())) { PackControls() } }
        ui.onNodeWithText(copy.detail).assertDoesNotExist()
        tap(copy.title)
        ui.onNodeWithText(copy.detail).assertExists()
        ui.onNodeWithText(copy.experimental).assertDoesNotExist()
        tap(copy.title)
        tap(copy.speech)
        ui.onNodeWithText(copy.detail).assertDoesNotExist()
        ui.onNodeWithText(copy.experimental).assertExists()
    }
}
