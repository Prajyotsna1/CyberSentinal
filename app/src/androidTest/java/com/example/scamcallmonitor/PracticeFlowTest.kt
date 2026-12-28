package com.example.scamcallmonitor

import android.app.NotificationManager
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.test.platform.app.InstrumentationRegistry
import com.example.scamcallmonitor.state.CallStateSource
import com.example.scamcallmonitor.state.TestMonitor
import com.example.scamcallmonitor.ui.*
import com.example.scamcallmonitor.ui.help.help
import com.example.scamcallmonitor.ui.practice.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class PracticeFlowTest {
    @get:Rule val ui = createCheckerRule()
    private fun tap(text: String) = ui.onNodeWithText(text).performScrollTo().assertIsDisplayed().performClick()

    @Test fun h01_allTopicsInFourLanguagesExplainBothChoicesWithoutEffects() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val notifications = context.getSystemService(NotificationManager::class.java)
        val before = notifications.activeNotifications.map { it.id }
        val history = ScamCallApplication.instance.history
        val saved = history.state.value.records
        var language by mutableStateOf(AppStrings.EN)
        ui.setContent {
            SaffronTheme {
                CompositionLocalProvider(LocalStrings provides language) {
                    key(language) { PracticeScreen { error("Unexpected navigation") } }
                }
            }
        }
        for (s in listOf(AppStrings.EN, AppStrings.HI, AppStrings.MR, AppStrings.HINGLISH)) {
            ui.runOnIdle { language = s }
            val copy = PracticeStrings(s)
            for (pair in s.practicePairs) {
                tap(pair.title)
                val seen = mutableSetOf<Example>()
                repeat(2) { index ->
                    ui.onNodeWithText(copy.title).assertIsDisplayed()
                    ui.onNodeWithText(s.help.dial).assertDoesNotExist()
                    ui.onNodeWithText(s.save).assertDoesNotExist()
                    val entry = listOf(pair.demand, pair.ordinary).single {
                        ui.onAllNodesWithText(it.message, substring = true).fetchSemanticsNodes().isNotEmpty()
                    }
                    assertTrue(seen.add(entry))
                    val danger = entry == pair.demand
                    val pause = pair.topic.ordinal % 2 == 0
                    tap(if (pause) copy.pause else copy.routine)
                    ui.waitUntil(5000) { ui.onAllNodesWithText(entry.explanation).fetchSemanticsNodes().isNotEmpty() }
                    ui.onNodeWithText(if (danger) s.check.danger else s.checkVerdictSafe).assertExists()
                    val feedback = if (danger) {
                        if (pause) copy.yes else copy.reconsider
                    } else if (pause) copy.careful else copy.ordinary
                    ui.onNodeWithText(feedback).assertExists()
                    tap(if (index == 0) copy.next else copy.finish)
                }
                ui.onNodeWithText(pair.title).assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, copy.done))
                ui.onNodeWithText(copy.progress(pair.topic.ordinal + 1, s.practicePairs.size)).assertExists()
            }
        }
        assertEquals(saved, history.state.value.records)
        assertEquals(before, notifications.activeNotifications.map { it.id })
    }

    @Test fun missedDemandOffersDifferentExamplesAndResetClearsProgress() {
        var language by mutableStateOf(AppStrings.EN)
        ui.setContent {
            SaffronTheme {
                CompositionLocalProvider(LocalStrings provides language) { PracticeScreen { error("Exit") } }
            }
        }
        for (s in listOf(AppStrings.EN, AppStrings.HI, AppStrings.MR, AppStrings.HINGLISH)) {
            ui.runOnIdle { language = s }
            val copy = PracticeStrings(s)
            val pair = s.practicePairs.first { it.topic == Topic.TASKS }
            fun answerBoth(item: PracticePair, alwaysPause: Boolean) {
                repeat(2) { index ->
                    val demand = ui.onAllNodesWithText(item.demand.message, substring = true).fetchSemanticsNodes().isNotEmpty()
                    if (!demand) ui.onNodeWithText(item.ordinary.message, substring = true).assertExists()
                    tap(if (alwaysPause) copy.pause else copy.routine)
                    val next = if (index == 0) copy.next else copy.finish
                    ui.waitUntil(5000) { ui.onAllNodesWithText(next).fetchSemanticsNodes().isNotEmpty() }
                    tap(next)
                }
            }
            tap(pair.title)
            answerBoth(pair, false)
            ui.onNodeWithText(copy.suggested).assertExists()
            tap("${copy.title} · ${pair.title}")
            answerBoth(s.followUp(pair), true)
            ui.onNodeWithText(copy.suggested).assertDoesNotExist()
            ui.onNodeWithText(copy.progress(1, s.practicePairs.size)).assertExists()
            tap(copy.reset)
            ui.onNodeWithText(copy.progress(0, s.practicePairs.size)).assertExists()
        }
    }

    @Test fun h01_homeAndTipsOpenTheSamePracticeWithoutResumingADemo() {
        val source = object : CallStateSource {
            override val supported = false
            override val permissionGranted = false
            override fun observe(onCall: (Boolean) -> Unit): () -> Unit = error("No phone access")
        }
        val monitor = TestMonitor(source, false, {})
        val s = AppStrings.EN
        val copy = PracticeStrings(s)
        ui.setContent {
            SaffronTheme {
                CompositionLocalProvider(LocalStrings provides s) { CyberSentinelApp(monitor) }
            }
        }
        tap(copy.title)
        ui.onNodeWithText(copy.topics).assertIsDisplayed()
        ui.onNodeWithContentDescription(s.back).performClick()
        ui.onNodeWithText(s.tipsTitle).assertExists()
        tap(copy.title)
        tap(s.practicePairs.first().title)
        ui.onNodeWithText(s.navHome).performClick()
        assertFalse(monitor.demo.state.value.isSimulation)
        ui.onNodeWithText(s.navTips).performClick()
        ui.onNodeWithText(copy.question).assertDoesNotExist()
    }
}
