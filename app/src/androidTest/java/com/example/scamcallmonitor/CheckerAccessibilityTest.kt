package com.example.scamcallmonitor

import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.example.scamcallmonitor.ui.*
import com.example.scamcallmonitor.ui.help.help
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class CheckerAccessibilityTest {
    @get:Rule val ui = createComposeRule()

    @Test fun u03_narrowDarkLayoutKeepsOneMaskedAnnouncementAndReachableActions() {
        var strings by mutableStateOf(AppStrings.EN)
        ui.setContent {
            SaffronTheme {
                val density = Density(LocalDensity.current.density, fontScale = 2f)
                CompositionLocalProvider(LocalStrings provides strings, LocalDensity provides density) {
                    Column(Modifier.width(320.dp).verticalScroll(rememberScrollState())) {
                        ScamCheckCard(onHelp = {})
                    }
                }
            }
        }
        val secret = "784301"
        ui.onNode(hasSetTextAction()).performTextInput("Account blocked! Tell me the OTP $secret")
        ui.onNodeWithText(strings.checkButton).performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        ui.waitUntil(5000) { ui.onAllNodesWithText(strings.check.danger).fetchSemanticsNodes().isNotEmpty() }
        for (s in listOf(AppStrings.EN, AppStrings.HI, AppStrings.MR, AppStrings.HINGLISH)) {
            ui.runOnIdle { strings = s }
            val panel = ui.onNodeWithText(s.check.danger).performScrollTo()
            panel.assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Assertive))
                .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
                .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.ContentDescription))
            val lines = panel.fetchSemanticsNode().config[SemanticsProperties.Text].map { it.text }
            val otp = if (s == AppStrings.HI || s == AppStrings.MR) "ओ टी पी" else "OTP"
            assertEquals(listOf(s.check.danger, s.check.pressuredCode, "$otp. ${s.check.hiddenCode}"), lines)
            ui.onNodeWithText(secret, substring = true, useUnmergedTree = true).assertDoesNotExist()
            for (label in listOf(s.check.danger, s.check.pressuredCode, s.help.title, s.payment.newCheck, s.check.add)) {
                val layouts = mutableListOf<TextLayoutResult>()
                ui.onNodeWithText(label, useUnmergedTree = true)
                    .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
                // Compose rounds the measured width to whole pixels. Check actual line edges,
                // allowing a single pixel of rounding for closely fitted text.
                assertTrue(label, layouts.isNotEmpty())
                for (layout in layouts) {
                    assertFalse(label, layout.didOverflowHeight)
                    for (line in 0 until layout.lineCount) {
                        assertFalse(label, layout.isLineEllipsized(line))
                        assertTrue(label, layout.getLineLeft(line) >= -1f)
                        assertTrue(label, layout.getLineRight(line) <= layout.size.width + 1f)
                    }
                }
            }
            for (label in listOf(s.help.title, s.check.add, s.payment.newCheck)) {
                ui.onNodeWithText(label).performScrollTo().assertIsDisplayed()
                    .assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
            }
        }
    }

    @Test fun u03_androidAccessibilityTreeDoesNotExposeEnteredDigits() {
        ui.setContent { SaffronTheme { ScamCheckCard(onHelp = {}) } }
        val field = ui.onNode(hasSetTextAction())
        field.performTextInput("OTP 784301")
        field.assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Password))
        ui.waitForIdle()
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        automation.waitForIdle(200, 3000)
        fun text(node: AccessibilityNodeInfo): String = buildString {
            append(node.text)
            append(node.contentDescription)
            repeat(node.childCount) { index -> node.getChild(index)?.let { append(text(it)) } }
        }
        // An Android system dialog can take focus even while Compose tests
        // can interact with the underlying activity. Never inspect a different
        // window and report that as a result for our password field.
        val root = requireNotNull(automation.rootInActiveWindow)
        assertEquals("Another window obscures the app",
            InstrumentationRegistry.getInstrumentation().targetContext.packageName, root.packageName.toString())
        val exposed = text(root)
        assertFalse(exposed.contains("784301"))
        assertTrue(exposed.contains("••••••"))
    }
}
