package com.example.scamcallmonitor.screening

import android.util.AtomicFile
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.example.scamcallmonitor.history.EncryptedFile
import com.example.scamcallmonitor.ui.AppStrings
import com.example.scamcallmonitor.ui.LocalStrings
import com.example.scamcallmonitor.ui.SaffronTheme
import com.example.scamcallmonitor.ui.settings.NumberRules
import com.example.scamcallmonitor.ui.settings.ScreeningStrings
import org.junit.Assert.*
import org.junit.Rule as TestRule
import org.junit.Test

class ScreeningTest {
    @get:TestRule val ui = createComposeRule()
    private val example = "+16505550123"
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun metadataRejectsUnknownCountryAndAmbiguousNationalNumbers() {
        assertEquals(example, validRuleNumber("+1 650-555-0123"))
        assertNull(validRuleNumber("6505550123"))
        assertNull(validRuleNumber("+99955550123"))
        assertNull(validRuleNumber("+1 911"))
    }

    @Test fun localStoreRoundTripRoleLossAndDamage() {
        // No real role requests or production writes in the instrumented suite.
        val file = context.noBackupFilesDir.resolve("screening.test")
        val encrypted = EncryptedFile(AtomicFile(file), "cs.screening.test")
        var access = Access.HELD
        val store = ScreeningStore(encrypted) { access }
        encrypted.write(null)
        try {
            assertEquals(Rules(), store.update())
            val armed = Rules(true, true, mapOf(example to Rule.BLOCK))
            store.update { armed }
            assertFalse(file.readBytes().decodeToString().contains(example))
            val results = mutableListOf<Boolean>()
            fun run() = store.screen(example, ScreeningReply(100, { 0 }, results::add))
            run()
            access = Access.MISSING
            run()
            access = Access.HELD
            run()
            assertEquals(listOf(true, false, false), results)
            assertEquals(armed.off(), store.update())
            file.writeBytes(byteArrayOf(0, 0))
            assertThrows(Exception::class.java) { store.update { armed } }
            assertEquals(2L, file.length())
        } finally {
            encrypted.write(null)
        }
    }

    @Test fun addEditAndRemoveWithNoPhoneRole() {
        val s = AppStrings.EN
        val copy = ScreeningStrings(s)
        var state by mutableStateOf(Rules())
        ui.setContent {
            SaffronTheme {
                CompositionLocalProvider(LocalStrings provides s) {
                    NumberRules(state, copy, false, {}) { state = it(state) }
                }
            }
        }
        fun tap(label: String) = ui.onNodeWithText(label).performScrollTo().performClick()
        tap(copy.add)
        val field = ui.onNode(hasSetTextAction())
        field.performTextInput("112")
        ui.onNodeWithText(s.save).assertIsNotEnabled()
        field.performTextReplacement("+1 650-555-0123")
        tap(copy.block)
        ui.onNodeWithText("$example · Block").assertExists()
        ui.onNodeWithText(s.save).assertIsDisplayed().performClick()
        ui.runOnIdle { assertEquals(Rule.BLOCK, state.entries[example]); assertFalse(state.enabled) }
        tap(s.change)
        tap(copy.allow)
        ui.onNodeWithText(s.save).assertIsDisplayed().performClick()
        ui.runOnIdle { assertEquals(Rule.ALLOW, state.entries[example]) }
        tap(s.delete)
        ui.onNode(hasText(s.delete) and hasClickAction()).performClick()
        ui.runOnIdle { assertTrue(state.entries.isEmpty()) }
    }
}
