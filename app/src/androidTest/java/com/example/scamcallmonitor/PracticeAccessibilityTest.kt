package com.example.scamcallmonitor

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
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
import com.example.scamcallmonitor.ui.help.*
import com.example.scamcallmonitor.ui.practice.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class PracticeAccessibilityTest {
    @get:Rule val ui = createComposeRule()
    private var language by mutableStateOf(AppStrings.EN)
    private val languages = listOf(AppStrings.EN, AppStrings.HI, AppStrings.MR, AppStrings.HINGLISH)

    private fun render(content: @Composable () -> Unit) {
        ui.setContent {
            SaffronTheme {
                val large = Density(LocalDensity.current.density, fontScale = 2f)
                CompositionLocalProvider(LocalDensity provides large, LocalStrings provides language) {
                    Box(Modifier.width(320.dp)) { key(language) { content() } }
                }
            }
        }
    }

    private fun verify(label: String) {
        val layouts = mutableListOf<TextLayoutResult>()
        ui.onNodeWithText(label, useUnmergedTree = true).performScrollTo().assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertTrue(layouts.isNotEmpty())
        for (layout in layouts) {
            assertFalse(label, layout.didOverflowHeight)
            for (line in 0 until layout.lineCount) {
                assertFalse(label, layout.isLineEllipsized(line))
                assertTrue(label, layout.getLineRight(line) <= layout.size.width + 1f)
            }
        }
    }

    private fun tap(label: String) {
        verify(label)
        ui.onNodeWithText(label).performScrollTo().assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
            .performClick()
    }

    @Test fun h01_u03_compareAfterBothAnswersWithoutLosingTheTopicName() {
        render { PracticeScreen { error("unexpected exit") } }
        for (s in languages) {
            ui.runOnIdle { language = s }
            val copy = PracticeStrings(s)
            val pair = s.practicePairs.first { it.topic == Topic.UPI }
            tap(pair.title)
            val first = listOf(pair.demand, pair.ordinary).single {
                ui.onAllNodesWithText(it.message, substring = true).fetchSemanticsNodes().isNotEmpty()
            }
            tap(copy.pause)
            ui.onNodeWithText(copy.compare).assertDoesNotExist()
            ui.waitUntil(5000) { ui.onAllNodesWithText(copy.next).fetchSemanticsNodes().isNotEmpty() }
            verify(first.explanation)
            tap(copy.next)
            tap(copy.routine)
            ui.waitUntil(5000) { ui.onAllNodesWithText(copy.compare).fetchSemanticsNodes().isNotEmpty() }
            val second = if (first == pair.demand) pair.ordinary else pair.demand
            ui.onNodeWithText(second.explanation)
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
                .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
            tap(copy.compare)
            verify("“${first.message}”")
            verify(first.explanation)
            tap(copy.hide)
            ui.onNodeWithText(first.explanation).assertDoesNotExist()
            tap(copy.finish)
            ui.onNodeWithText(pair.title).assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.ContentDescription))
            verify(copy.progress(1, 6))
        }
    }

    @Test fun h02_u03_editingUpdatesOnePreviewAndKeepsTheChoiceAndCancelReachable() {
        render { CheckInDialog({}, { error("unexpected share") }) }
        for (s in languages) {
            ui.runOnIdle { language = s }
            val copy = CheckInStrings(s)
            tap(copy.label(Request.TALK))
            tap(copy.label(Subject.PAYMENT))
            ui.onNodeWithText(copy.label(Subject.PAYMENT)).assertIsSelected()
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
            ui.onNodeWithText(copy.label(Subject.OMIT)).assertIsNotSelected()
            val note = CheckIn(Request.TALK, Subject.PAYMENT).text(copy)
            verify(note)
            ui.onNodeWithText(note)
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
            verify(copy.choose)
            tap(s.cancel)
        }
    }
}
