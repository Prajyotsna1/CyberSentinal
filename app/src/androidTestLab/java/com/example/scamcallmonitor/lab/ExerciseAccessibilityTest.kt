package com.example.scamcallmonitor.lab

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.example.scamcallmonitor.ui.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class ExerciseAccessibilityTest {
    @get:Rule val ui = createComposeRule()
    private var language by mutableStateOf(AppStrings.EN)

    private fun verify(label: String) {
        val lines = mutableListOf<TextLayoutResult>()
        ui.onNodeWithText(label, useUnmergedTree = true).performScrollTo().assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(lines) }
        assertTrue(label, lines.isNotEmpty())
        for (layout in lines) {
            assertFalse(label, layout.didOverflowHeight)
            for (line in 0 until layout.lineCount) {
                assertFalse(label, layout.isLineEllipsized(line))
                assertTrue(label, layout.getLineRight(line) <= layout.size.width + 1f)
            }
        }
    }

    private fun tap(label: String) {
        verify(label)
        ui.onNodeWithText(label).performScrollTo().assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp).performClick()
    }

    @Test fun l02_u03_consentWarningAndWithdrawalAtDoubleFontSize() {
        ui.setContent {
            SaffronTheme {
                val density = Density(LocalDensity.current.density, fontScale = 2f)
                CompositionLocalProvider(LocalDensity provides density, LocalStrings provides language) {
                    Box(Modifier.width(320.dp)) {
                        key(language) {
                            val panel = requireNotNull(rememberCallPreview())
                            if (panel.showOnHome) panel.Home { error("unexpected help") }
                            else Box(Modifier.verticalScroll(rememberScrollState())) { panel.Setup {} }
                        }
                    }
                }
            }
        }
        for (s in listOf(AppStrings.EN, AppStrings.HI, AppStrings.MR, AppStrings.HINGLISH)) {
            ui.runOnIdle { language = s }
            val copy = ExerciseStrings(s)
            verify(copy.audio)
            verify(copy.preview)
            tap(copy.mine)
            tap(copy.theirs)
            ui.waitUntil(5000) { ui.onAllNodesWithText(copy.ready).fetchSemanticsNodes().isNotEmpty() }
            tap(copy.start)
            tap(copy.next)
            ui.waitUntil(5000) { ui.onAllNodesWithText(s.check.danger).fetchSemanticsNodes().isNotEmpty() }
            verify(s.check.danger)
            ui.onNodeWithText(s.check.danger).assert(
                SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Assertive))
            verify(copy.warning)
            verify(copy.end)
            tap(copy.withdraw)
            verify(copy.problem(Interruption.WITHDRAWN))
            tap(copy.stop)
            ui.onNodeWithText(copy.start).assertIsNotEnabled()
        }
    }
}
