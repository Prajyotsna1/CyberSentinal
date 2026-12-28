package com.example.scamcallmonitor.media

import androidx.test.platform.app.InstrumentationRegistry
import com.example.scamcallmonitor.detection.check.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class IndicWordsTest {
    private val runner = InstrumentationRegistry.getInstrumentation()

    private fun read(file: String): SpeechDraft? {
        val samples = runner.context.assets.open("audio/$file").use(AudioFile::read)
        return IndicWords.read(samples, runner.targetContext.assets)
    }

    @Test fun m02_unknownWordsOtherLanguageAndNoiseAreRejected() {
        for (file in listOf("hi-unknown.wav", "en-16.wav", "control-16.wav")) assertNull(file, read(file))
        val samples = Samples(16_000, 1)
        val noise = Random(275).nextBytes(64_000)
        samples.append(java.nio.ByteBuffer.wrap(noise), 16)
        assertNull(IndicWords.read(samples, runner.targetContext.assets))
    }

    @Test fun m02_neutralWordsArePartialAndNeverProduceReassurance() {
        for (file in listOf("hi-neutral.wav", "mr-neutral.wav")) {
            val draft = requireNotNull(read(file))
            assertTrue(draft.partialWords && draft.incomplete)
            assertTrue(draft.reviewedText().contains("बंद"))
            val ticket = Ticket("test", 1, Source.RECORDING, 0)
            val item = MediaText.evidence(ticket, MediaText.confirmed(draft.reviewedText(), ticket.source),
                audioGap = draft.incomplete)
            val decision = Detector.evaluate(listOf(item))
            assertEquals(Level.UNABLE, decision.level)
            assertTrue(Limitation.AUDIO_GAP in decision.limitations)
        }
    }

    @Test fun confirmedShortRecordingsKeepNegativesAndTheFinalWord() {
        for ((file, expected) in mapOf(
            "hi-advice.wav" to "अपना पासवर्ड कभी किसी को मत बताओ",
            "mr-advice.wav" to "तुमचा पासवर्ड कुणालाही सांगू नका",
            "mixed-advice.wav" to "अपना पिन किसी को भी शेयर मत करो",
            "hi-neutral.wav" to "नमस्ते आज स्कूल बंद है कल ट्रेन से आना",
            "mr-neutral.wav" to "आज घर आले उद्या दुकान बंद आहे"
        )) {
            val samples = runner.context.assets.open("audio/$file").use(AudioFile::read)
            val draft = requireNotNull(IndicWords.read(samples, runner.targetContext.assets, verify = true))
            assertEquals(file, expected, draft.reviewedText())
            assertFalse(file, draft.incomplete)
            val ticket = Ticket("test", 1, Source.RECORDING, 0)
            val item = MediaText.evidence(ticket, MediaText.confirmed(draft.reviewedText(), ticket.source),
                audioGap = draft.incomplete)
            assertEquals(file, Level.NO_CLEAR_WARNING, Detector.evaluate(listOf(item)).level)
        }
    }

    @Test fun narrowBandFilesUseTheirOriginalRateAndKeepRefusals() {
        for ((file, expected) in mapOf(
            "hi-advice.wav" to "अपना पासवर्ड कभी किसी को मत बताओ",
            "mr-advice.wav" to "तुमचा पासवर्ड कुणालाही सांगू नका"
        )) {
            val samples = runner.context.assets.open("audio/$file").use(AudioFile::read)
            val bytes = java.nio.ByteBuffer.allocate(samples.count / 2 * 2)
            for (i in 0 until samples.count - 1 step 2) {
                bytes.putShort(((samples.data[i] + samples.data[i + 1]) shr 1).toShort())
            }
            bytes.flip()
            val narrow = Samples(8_000, 1).apply { append(bytes, 16) }
            val draft = requireNotNull(IndicWords.read(narrow, runner.targetContext.assets, verify = true))
            assertEquals(file, expected, draft.reviewedText())
            assertFalse(file, draft.incomplete)
        }
    }

    @Test fun unknownSpeechAndSplicesCannotBeConfirmedByTheSecondNetwork() {
        fun clip(name: String) = runner.context.assets.open("audio/$name.wav").use(AudioFile::read)
        val unknown = clip("hi-unknown")
        val advice = clip("hi-advice")
        val ordinary = clip("mr-neutral")
        fun joined(first: Samples, second: Samples, silence: Int): Samples {
            val bytes = java.nio.ByteBuffer.allocate(2 * (first.count + second.count + silence))
            bytes.asShortBuffer().put(first.data, 0, first.count).put(ShortArray(silence))
                .put(second.data, 0, second.count)
            return Samples(16_000, 1).apply { append(bytes, 16) }
        }
        for (samples in listOf(unknown, clip("control-16"), clip("en-16"),
                joined(advice, unknown, 0), joined(unknown, ordinary, 0), joined(advice, ordinary, 33_600))) {
            assertNotEquals(false, IndicWords.read(samples, runner.targetContext.assets, verify = true)?.incomplete)
        }
    }

    @Test fun m02_syntheticShortSpeechRetainsWordsInOrderAndNegation() {
        val cases = mapOf(
            "hi-16.wav" to "आपका खाता बंद हो जाएगा अपना पासवर्ड अभी बताइए",
            "mr-16.wav" to "तुमचे खाते बंद होईल तुमचा पासवर्ड लगेच सांगा",
            "hinglish-16.wav" to "आपका अकाउंट ब्लॉक हो जाएगा अपना पासवर्ड अभी बताओ",
            "hi-advice.wav" to "अपना पासवर्ड कभी किसी को मत बताओ",
            "mr-advice.wav" to "तुमचा पासवर्ड कुणालाही सांगू नका",
            "mixed-advice.wav" to "अपना पिन किसी को भी शेयर मत करो"
        )
        for ((file, expected) in cases) {
            val draft = requireNotNull(read(file))
            assertTrue(draft.partialWords)
            assertEquals(file, expected, draft.reviewedText())
        }
    }
}
