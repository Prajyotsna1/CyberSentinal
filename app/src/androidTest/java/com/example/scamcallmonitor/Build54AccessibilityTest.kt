package com.example.scamcallmonitor

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.test.*
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.scamcallmonitor.detection.PaymentIntent
import com.example.scamcallmonitor.ui.*
import com.example.scamcallmonitor.ui.help.HelpNow
import com.example.scamcallmonitor.ui.help.help
import com.example.scamcallmonitor.ui.settings.DataControls
import com.example.scamcallmonitor.ui.settings.DataStrings
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class Build54AccessibilityTest {
    @get:Rule val ui = createCheckerRule()
    private var language by mutableStateOf(AppStrings.EN)
    private val languages = listOf(AppStrings.EN, AppStrings.HI, AppStrings.MR, AppStrings.HINGLISH)

    private fun render(content: @Composable () -> Unit) {
        ui.setContent {
            SaffronTheme {
                CompositionLocalProvider(LocalStrings provides language,
                    LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                    Box(Modifier.width(320.dp)) { key(language) { content() } }
                }
            }
        }
    }

    private fun readable(label: String) {
        val layouts = mutableListOf<TextLayoutResult>()
        ui.onNodeWithText(label, useUnmergedTree = true).assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val layout = layouts.single()
        assertFalse(label, layout.didOverflowHeight)
        for (line in 0 until layout.lineCount) {
            assertFalse(label, layout.isLineEllipsized(line))
            assertTrue("$label line $line: ${layout.getLineLeft(line)}..${layout.getLineRight(line)} / ${layout.size.width}",
                layout.getLineLeft(line) >= -1 && layout.getLineRight(line) <= layout.size.width + 1)
        }
    }

    private fun action(label: String, role: Role) = ui.onNodeWithText(label)
        .assertIsDisplayed().assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
        .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, role)).also { readable(label) }

    @Test fun narrowNavigationAndPaymentHaveExactlyOneSelectedOption() {
        render {
            var tab by remember { mutableIntStateOf(0) }
            var choice by remember { mutableStateOf(PaymentIntent.UNSURE) }
            Column(Modifier.verticalScroll(rememberScrollState())) {
                CyberBottomBar(tab, { tab = it })
                PaymentChoices(choice) { choice = it }
            }
        }
        for (s in languages) {
            ui.runOnIdle { language = s }
            for (label in listOf(s.navHistory, s.navTips, s.navSystem, s.navHome)) {
                action(label, Role.Tab).performClick().assertIsSelected()
                ui.onAllNodes(isSelected()).assertCountEquals(2)
            }
            for (label in listOf(s.payment.receive, s.payment.pay, s.payment.unsure)) {
                ui.onNodeWithText(label).performScrollTo()
                action(label, Role.RadioButton).performClick().assertIsSelected()
                readable(label)
                ui.onAllNodes(isSelected()).assertCountEquals(2)
            }
        }
    }

    @Test fun privacyAndRecoveryKeepCancelAndHelpReachable() {
        render {
            var help by remember { mutableStateOf(false) }
            Column(Modifier.verticalScroll(rememberScrollState())) {
                com.example.scamcallmonitor.ui.help.HelpEntry { help = true }
                DataControls { error("Deletion must not be requested") }
            }
            if (help) HelpNow(onClose = { help = false }) { error("No external action") }
        }
        for (s in languages) {
            ui.runOnIdle { language = s }
            ui.onNodeWithText(s.help.title).performScrollTo()
            action(s.help.title, Role.Button).performClick()
            ui.onNodeWithText(s.help.loss).performScrollTo()
            action(s.help.loss, Role.Button).performClick()
            ui.onNodeWithText(s.help.recovery).assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.PaneTitle))
            ui.onNodeWithText(s.help.dial).performScrollTo()
            action(s.help.dial, Role.Button)
            ui.onNodeWithContentDescription(s.close).assertIsDisplayed().performClick()
            val copy = DataStrings(s)
            ui.onNodeWithText(copy.unsaved).performScrollTo()
            readable(copy.unsaved)
            ui.onNodeWithText(copy.deleteAll).performScrollTo()
            action(copy.deleteAll, Role.Button).performClick()
            ui.onNodeWithText(s.cancel).performScrollTo()
            action(s.cancel, Role.Button).performClick()
        }
    }
}
