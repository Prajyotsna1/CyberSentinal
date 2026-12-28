package com.example.scamcallmonitor

import android.media.AudioFormat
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
import java.nio.ByteBuffer
import java.nio.ByteOrder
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

    @Test fun playoutCanChangeRateOnlyBetweenCompleteOutputSamples() {
        val buffer = ChannelBuffer()
        var blocks = 0
        fun feed(rate: Int, count: Int, sample: Short) {
            val data = ByteBuffer.allocate(count * 2).order(ByteOrder.LITTLE_ENDIAN)
            repeat(count) { data.putShort(sample) }
            data.rewind()
            buffer.append(data, 16, rate, 1, count) { pcm ->
                blocks++
                assertEquals(1600, pcm.size)
                assertTrue(pcm.take(320).all { it.toInt() == 0 })
                assertTrue(pcm.drop(320).all { it.toInt() == 1000 })
            }
        }
        feed(8000, 160, 0)
        feed(16000, 1280, 1000)
        assertEquals(1, blocks)
        feed(44100, 1, 0)
        assertThrows(IllegalArgumentException::class.java) { feed(16000, 1, 0) }
    }

    @Test fun fixtureCapturePreservesPcmAndWaitsForCompletionBeforeReplay() {
        val assets = InstrumentationRegistry.getInstrumentation().targetContext.assets
        val voice = TestVoice(assets)
        val clip = assets.open("exercise/near.wav").use(AudioFile::read)
        val frame = ByteBuffer.allocateDirect(320).order(ByteOrder.LITTLE_ENDIAN)
        try {
            // Count actual frames sent, including silence before the first clip.
            voice.onBuffer(frame, AudioFormat.ENCODING_PCM_16BIT, 1, 48000, 320, 0L)
            assertEquals(0L, voice.capturedFrames())
            voice.onBuffer(frame, AudioFormat.ENCODING_PCM_16BIT, 2, 16000, 320, 0L)
            assertEquals(80L, voice.capturedFrames())
            assertTrue(voice.canRepeat())
            voice.say("near.wav")
            for (start in 0..clip.count + 160 step 160) {
                assertFalse(voice.canRepeat())
                frame.clear()
                repeat(160) { frame.putShort(1234) }
                voice.onBuffer(frame, AudioFormat.ENCODING_PCM_16BIT, 1, 16000, 320, 0L)
                assertEquals(80L + start + 160, voice.capturedFrames())
                frame.rewind()
                repeat(160) { i ->
                    val expected = if (start + i < clip.count) clip.data[start + i].toInt() else 0
                    assertEquals(expected, frame.short.toInt())
                }
            }
        } finally {
            voice.clear()
            clip.data.fill(0)
        }
    }

    @Test fun briefPauseBetweenClausesKeepsTheWholeUtterance() {
        val stream = SpeechWindows()
        val speech = ShortArray(1600) { 700 }
        val quiet = ShortArray(1600)
        // The first scheduled read at 2.5 s falls in the 400 ms pause.
        for (i in 1..47) {
            val block = if (i in 1..22 || i in 27..42) speech else quiet
            val window = stream.append(block, i * 1600L, true)
            when (i) {
                40 -> assertFalse(requireNotNull(window).endpoint)
                47 -> {
                    assertTrue(requireNotNull(window).endpoint)
                    assertEquals(0L, window.first)
                    assertEquals(i * 1600, window.pcm.size)
                }
                else -> assertNull(window)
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
            repeat(5) { i ->
                val window = stream.append(ShortArray(1600), (41L + i) * 1600, true)
                if (i == 4) {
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
                Spoken.EN -> "exercise/near.wav"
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
