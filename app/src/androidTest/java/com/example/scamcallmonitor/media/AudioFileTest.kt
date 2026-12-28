package com.example.scamcallmonitor.media

import android.os.Bundle
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import com.example.scamcallmonitor.detection.check.*
import org.junit.Assert.*
import org.junit.Test
import java.io.*
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files

class AudioFileTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val assets = instrumentation.context.assets

    @Test fun floatWavIsClippedAndDownmixedWithoutReinterpretingIntegerPcm() {
        fun wave(extended: Boolean, sample: Float = .5f): ByteArray {
            val fmt = if (extended) 40 else 16
            val data = ByteBuffer.allocate(28 + fmt + 2000 * 8).order(ByteOrder.LITTLE_ENDIAN)
            data.put("RIFF".toByteArray()).putInt(data.capacity() - 8).put("WAVEfmt ".toByteArray())
                .putInt(fmt).putShort(if (extended) (-2).toShort() else 3).putShort(2)
                .putInt(16000).putInt(128000).putShort(8).putShort(32)
            if (extended) data.putShort(22).putShort(32).putInt(3)
                .put(byteArrayOf(3,0,0,0,0,0,16,0,-128,0,0,-86,0,56,-101,113))
            data.put("data".toByteArray()).putInt(16000)
            repeat(2000) { i ->
                val value = when (i % 4) { 0 -> sample; 1 -> 1.5f; 2 -> -2f; else -> -.5f }
                data.putFloat(value).putFloat(if (i % 4 == 3) .5f else value)
            }
            return data.array()
        }
        for (extended in listOf(false, true)) {
            val result = AudioFile.read(wave(extended).inputStream())
            assertEquals(2000, result.count)
            assertArrayEquals(shortArrayOf(16384, 32767, -32768, 0), result.data.copyOfRange(1996, 2000))
        }
        val pcm = wave(false).apply { this[20] = 1 }
        assertEquals(0x3f00, AudioFile.read(pcm.inputStream()).data.first().toInt())
        for (bad in listOf(wave(false, Float.NaN), wave(true, Float.POSITIVE_INFINITY),
            wave(false).apply { this[34] = 16; this[32] = 4 },
            wave(true).apply { this[44] = 7 }, wave(true).apply { this[36] = 0 })) {
            assertThrows(IllegalArgumentException::class.java) { AudioFile.read(bad.inputStream()) }
        }
    }

    @Test fun m02_decodesMonoWavAndStereoAacButRejectsOtherContainersAndLimits() {
        for (file in listOf("en-16.wav", "en.m4a")) {
            val audio = assets.open("audio/$file").use(AudioFile::read)
            assertTrue(audio.count in 64000..80000)
            assertTrue(audio.audible)
        }
        val valid = assets.open("audio/en-16.wav").use { it.readBytes() }
        for (bad in listOf("OggS....OpusHead".toByteArray(), valid.copyOf(512),
            valid.clone().apply { this[22] = 3 }, valid.clone().apply { this[20] = 7 })) {
            assertThrows(IllegalArgumentException::class.java) { AudioFile.read(bad.inputStream()) }
        }
        val tooLong = ByteBuffer.allocate(44 + 8000 * 601).order(ByteOrder.LITTLE_ENDIAN)
        tooLong.put("RIFF".toByteArray()).putInt(tooLong.capacity() - 8).put("WAVEfmt ".toByteArray())
            .putInt(16).putShort(1).putShort(1).putInt(8000).putInt(8000).putShort(1).putShort(8)
            .put("data".toByteArray()).putInt(tooLong.capacity() - 44)
        tooLong.array()[45] = 10
        assertThrows(IllegalArgumentException::class.java) { AudioFile.read(tooLong.array().inputStream()) }
        var bytesRead = 0
        assertThrows(IllegalArgumentException::class.java) {
            AudioFile.read(object : InputStream() {
                override fun read() = 0
                override fun read(b: ByteArray, off: Int, len: Int) = len.also { bytesRead += len }
            })
        }
        assertEquals(AudioFile.MAX_BYTES + 1, bytesRead)
        assertThrows(InterruptedIOException::class.java) {
            try {
                Thread.currentThread().interrupt()
                AudioFile.read(valid.inputStream())
            } finally { Thread.interrupted() }
        }
    }

    @Test fun m01_signedManifestAndOptionalNativeEvaluation() {
        val root = Files.createTempDirectory(context.cacheDir.toPath(), "speech-test").toFile()
        val pack = SpeechPack(root, context.assets) { file, model -> FileSpeech.selfTest(file, model, context.assets) }
        try {
            for (model in SpeechModel.entries) {
                val bytes = context.assets.open("speech-${model.name.lowercase()}.blocks").use { it.readBytes() }
                assertTrue(model.trusted(bytes))
                bytes[0] = (bytes[0].toInt() xor 1).toByte()
                assertFalse(model.trusted(bytes))
                assertFalse(pack.install(model, bytes.inputStream()))
            }
            assertNull(pack.current())
            val selected = InstrumentationRegistry.getArguments().getString("exerciseSpeech") ?: return
            val model = SpeechModel.valueOf(selected)
            val file = File(context.cacheDir, "fixture-speech")
            assertTrue(file.inputStream().use { pack.install(model, it) })
            assertEquals(model, pack.current())
            assertFalse(pack.install(model, ByteArray(1 shl 20).inputStream()))
            val failure = SpeechPack(root, context.assets) { _, _ -> false }
            assertFalse(file.inputStream().use { failure.install(model, it) })
            assertEquals(model, pack.current())
            for (error in listOf(IOException("simulated storage failure"), InterruptedIOException())) {
                val interrupted = SpeechPack(root, context.assets) { _, _ -> throw error }
                assertThrows(IOException::class.java) { file.inputStream().use { interrupted.install(model, it) } }
                assertEquals(model, pack.current())
            }
            assertFalse(root.resolve("pending").exists())
            val cases = listOf(
                "en-16.wav" to "en", "en.m4a" to "en", "control-16.wav" to "en",
                "hi-16.wav" to "hi", "mr-16.wav" to "mr", "hinglish-16.wav" to "hi-Latn",
                "hi-advice.wav" to "hi", "mr-advice.wav" to "mr", "mixed-advice.wav" to "hi-Latn",
                "mr-demand.wav" to "mr", "mixed-demand.wav" to "hi-Latn"
            )
            for ((name, lang) in cases) {
                val start = SystemClock.elapsedRealtime()
                val draft = assets.open("audio/$name").use { pack.read(it, lang) }
                assertTrue(draft.spans.all { it.start in 0 until it.end && it.text.none(Char::isDigit) })
                val text = draft.reviewedText()
                val ticket = Ticket("test", 1, Source.RECORDING, 0)
                val item = MediaText.evidence(ticket, MediaText.confirmed(text, Source.RECORDING),
                    audioGap = draft.incomplete)
                val decision = Detector.evaluate(listOf(item)).level
                val elapsed = SystemClock.elapsedRealtime() - start
                when {
                    name.startsWith("control") -> assertEquals(name, Level.NO_CLEAR_WARNING, decision)
                    "advice" in name -> {
                        assertTrue(name, item.facts.any { it.kind == Kind.PROTECTIVE })
                        assertFalse(name, item.facts.any { it.kind.stage == Stage.DEMAND })
                        if (model == SpeechModel.Tiny) {
                            val expected = when (lang) {
                                "hi" -> "अपना पासवर्ड कभी किसी को मत बताओ"
                                "mr" -> "तुमचा पासवर्ड कुणालाही सांगू नका"
                                else -> "अपना पिन किसी को भी शेयर मत करो"
                            }
                            assertEquals(name, expected, draft.reviewedText(draft.spans.map { it.original ?: it.text }))
                            assertFalse(name, draft.incomplete)
                        }
                        assertEquals(name, if (draft.incomplete) Level.UNABLE else Level.NO_CLEAR_WARNING, decision)
                    }
                    else -> {
                        assertTrue(name, item.facts.any { it.kind == Kind.GIVE_CODE || it.kind == Kind.GIVE_PIN })
                        if ("-16" in name) assertTrue(name, item.facts.any { it.kind == Kind.THREAT })
                        assertEquals(name, Level.DANGER, decision)
                    }
                }
                val id = name.replace("-16", "").replace('-', '_').replace('.', '_')
                instrumentation.sendStatus(0, Bundle().apply {
                    putString("stream", "\n$id,${model.version},$decision,$elapsed\n")
                })
            }
            // The active file must still be authenticated after a successful read.
            RandomAccessFile(root.resolve("model"), "rw").use {
                val offset = it.length() - 1
                it.seek(offset)
                val byte = it.read()
                it.seek(offset)
                it.write(byte xor 1)
            }
            assertNull(pack.current())
            assertTrue(pack.remove())
            assertNull(pack.current())
        } finally {
            root.deleteRecursively()
        }
    }
}
