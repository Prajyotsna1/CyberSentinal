package com.example.scamcallmonitor

import android.os.SystemClock
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.test.platform.app.InstrumentationRegistry
import com.example.scamcallmonitor.detection.check.*
import com.example.scamcallmonitor.media.*
import com.example.scamcallmonitor.pilot.*
import com.example.scamcallmonitor.ui.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

class PilotValidationTest {
    @get:Rule val ui = createComposeRule()

    @Test fun warningAtDoubleFontSizeOffersThreeIndependentActionsInEveryLanguage() {
        val language = mutableStateOf(AppStrings.EN)
        val actions = mutableListOf<String>()
        val warning = Warning(Level.DANGER, Reason.MONEY_OUT, setOf(Kind.SEND_MONEY), true)
        ui.setContent {
            SaffronTheme {
                CompositionLocalProvider(LocalStrings provides language.value,
                    LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        WarningNotice(warning, { actions += "keep" }, { actions += "stop" }, { actions += "end" })
                    }
                }
            }
        }
        for (strings in listOf(AppStrings.EN, AppStrings.HI, AppStrings.MR, AppStrings.HINGLISH)) {
            ui.runOnIdle { language.value = strings }
            val s = PilotStrings(strings)
            ui.onNode(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Assertive))
                .performScrollTo().assertIsDisplayed()
            for (label in listOf(s.keep, s.stop, s.end)) {
                ui.onNodeWithText(label).performScrollTo().assertIsDisplayed().assertHasClickAction().performClick()
            }
            ui.runOnIdle {
                assertEquals(listOf("keep", "stop", "end"), actions)
                actions.clear()
            }
        }
    }

    @Test fun firstReadingIsProvisionalAndChangedNegationCannotWarn() {
        val positive = "Please approve the transfer."
        for (revised in listOf(positive, "Never approve the transfer.")) {
            val stream = SpeechWindows()
            val block = ShortArray(1600) { 800 }
            repeat(40) { index ->
                val window = stream.append(block, 1600L * (index + 1), true) ?: return@repeat
                val draft = SpeechDraft(listOf(
                    SpeechSpan(0, 220, if (index == 24) positive else revised),
                    SpeechSpan(220, (index + 1) * 10, "Following words")
                ))
                val final = stream.accept(window, draft)
                if (index == 24 || revised != positive) assertNull(final)
                else {
                    assertEquals(39, index)
                    assertEquals(positive, final?.text)
                    assertEquals(35200L, final?.end)
                }
            }
            repeat(4) { i ->
                val window = stream.append(ShortArray(1600), (41L + i) * 1600, true)
                if (i == 3) {
                    assertNotNull(window)
                    assertEquals(if (positive == revised) 35200L else 0L, window!!.first)
                    assertTrue(window.endpoint)
                }
            }
            stream.reset()
        }
    }

    @Test fun requiredLocalPacksDecodeTheirKnownClips() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("packs") == "yes")
        val assets = InstrumentationRegistry.getInstrumentation().targetContext.assets
        for (language in Spoken.entries) {
            val fixture = when (language) {
                Spoken.EN -> "near.wav"
                Spoken.HI, Spoken.MIXED -> "speech-hi.wav"
                Spoken.MR -> "speech-mr.wav"
            }
            val source = assets.open(fixture).use(AudioFile::read)
            val samples = source.data.copyOf(source.count)
            val started = SystemClock.elapsedRealtime()
            try {
                val draft = decodeWindow(samples, language)
                check(draft.reviewedText().isNotBlank())
                val duration = SystemClock.elapsedRealtime() - started
                android.util.Log.i("FixtureTiming", "language=${language.code} syntheticDecodeMs=$duration")
            } finally {
                samples.fill(0)
                source.data.fill(0)
            }
        }
    }
}
