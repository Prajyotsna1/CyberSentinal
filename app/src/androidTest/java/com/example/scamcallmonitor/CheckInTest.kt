package com.example.scamcallmonitor

import android.content.Intent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.*
import androidx.test.platform.app.InstrumentationRegistry
import com.example.scamcallmonitor.state.CallStateSource
import com.example.scamcallmonitor.state.TestMonitor
import com.example.scamcallmonitor.ui.*
import com.example.scamcallmonitor.ui.help.*
import com.example.scamcallmonitor.ui.practice.PracticeStrings
import com.example.scamcallmonitor.ui.practice.practicePairs
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class CheckInTest {
    @get:Rule val ui = createCheckerRule()
    private val s = AppStrings.EN
    private val copy = CheckInStrings(s)
    private val launches = mutableListOf<Intent>()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val source = object : CallStateSource {
        override val supported = false
        override val permissionGranted = false
        override fun observe(onCall: (Boolean) -> Unit): () -> Unit = error("No phone access")
    }

    private fun dashboard(available: Boolean = true) {
        val monitor = TestMonitor(source, false, {})
        ui.setContent {
            SaffronTheme {
                CompositionLocalProvider(LocalStrings provides s) {
                    CyberSentinelApp(monitor, launchChooser = { launches.add(it); available })
                }
            }
        }
    }

    private fun tap(label: String) = ui.onNodeWithText(label).performScrollTo().performClick()

    private fun openCheckIn() {
        // Help and the editor are separate Android windows. The editor heading
        // repeats the action label, and its controls can attach on the next frame.
        ui.onNode(hasText(copy.title) and hasClickAction()).performScrollTo().performClick()
        val option = hasText(copy.label(Request.TALK)) and hasClickAction()
        ui.waitUntil(5_000) {
            val size = ui.onAllNodes(option).fetchSemanticsNodes().singleOrNull()?.size
            size != null && size.width > 0 && size.height > 0
        }
        ui.onNodeWithText(CheckIn().text(copy)).assertExists()
    }

    @Suppress("DEPRECATION")
    private fun assertPlainTextOnly(chooser: Intent, expected: String) {
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        val payload = requireNotNull(chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT))
        assertEquals(Intent.ACTION_SEND, payload.action)
        assertEquals("text/plain", payload.type)
        assertEquals(setOf(Intent.EXTRA_TEXT), payload.extras!!.keySet())
        assertEquals(expected, payload.getStringExtra(Intent.EXTRA_TEXT))
        for (intent in listOf(payload, chooser)) {
            assertNull(intent.component)
            assertNull(intent.data)
            assertNull(intent.clipData)
            assertEquals(0, intent.flags and (Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION))
        }
        assertTrue(chooser.getParcelableArrayExtra(Intent.EXTRA_EXCLUDE_COMPONENTS)!!.isNotEmpty())
    }

    @Test fun h02_cancelFromHelpAndLeavingPracticeRetainNoDraft() {
        dashboard()
        ui.onNodeWithText(s.help.title).performClick()
        openCheckIn()
        tap(copy.label(Request.TALK))
        tap(copy.label(Subject.PAYMENT))
        val edited = CheckIn(Request.TALK, Subject.PAYMENT).text(copy)
        ui.onNodeWithText(edited).assertExists()
        tap(s.cancel)
        ui.onNodeWithText(edited).assertDoesNotExist()
        openCheckIn()
        ui.onNodeWithText(CheckIn().text(copy)).assertExists()
        tap(s.cancel)
        ui.onNodeWithContentDescription(s.close).performClick()
        tap(PracticeStrings(s).title)
        tap(s.practicePairs.first().title)
        ui.onNodeWithText(copy.title).assertDoesNotExist()
        ui.onNodeWithText(copy.choose).assertDoesNotExist()
        assertTrue(launches.isEmpty())
    }

    @Test fun h02_onlyTheExplicitlyPreviewedNoteLeavesAResultAndNoDraftSurvives() {
        dashboard()
        ui.onNode(hasSetTextAction()).performTextInput("upi://pay?pa=fixture@invalid&am=2000")
        tap(s.checkButton)
        ui.waitUntil(5000) { ui.onAllNodesWithText("₹2,000.00").fetchSemanticsNodes().isNotEmpty() }
        openCheckIn()
        tap(copy.label(Subject.PAYMENT))
        val expected = "Please call me on my usual number. I want to check a payment request."
        ui.onNodeWithText(expected).assertExists()
        assertTrue(launches.isEmpty())
        tap(copy.choose)
        assertPlainTextOnly(launches.single(), expected)
        ui.onNodeWithText(copy.choose).assertDoesNotExist()
        ui.onNodeWithText("₹2,000.00").assertExists()
        openCheckIn()
        ui.onNodeWithText(expected).assertDoesNotExist()
        ui.onNodeWithText(CheckIn().text(copy)).assertExists()
        tap(s.cancel)
        assertEquals(1, launches.size)
    }

    @Test fun h02_noChooserShowsAFallbackAndNeverClaimsDelivery() {
        dashboard(available = false)
        ui.onNodeWithText(s.help.title).performClick()
        openCheckIn()
        tap(copy.choose)
        ui.onNodeWithText(copy.failed).assertExists()
        tap(s.cancel)
        ui.onNodeWithText(copy.failed).assertDoesNotExist()
        assertEquals(1, launches.size)
    }

    @Test fun h02_allLocalisedEditsAreTextOnlyWithNoRecipientOrIdentifier() {
        for (language in listOf(AppStrings.EN, AppStrings.HI, AppStrings.MR, AppStrings.HINGLISH)) {
            val strings = CheckInStrings(language)
            val versions = mutableSetOf<String>()
            for (request in Request.entries) for (subject in Subject.entries) {
                val note = CheckIn(request, subject)
                val text = note.text(strings)
                assertTrue(versions.add(text))
                assertFalse(text.any { it.isDigit() || it in "@:/+" })
                assertPlainTextOnly(note.chooser(context, strings), text)
            }
        }
        assertTrue(launches.isEmpty())
    }
}
