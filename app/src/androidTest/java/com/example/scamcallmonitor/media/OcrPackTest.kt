package com.example.scamcallmonitor.media

import android.graphics.*
import androidx.test.platform.app.InstrumentationRegistry
import com.example.scamcallmonitor.detection.check.*
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InterruptedIOException
import java.nio.file.Files

class OcrPackTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun m01_m02_invalidInputNeverActivatesAndOptionalPackSurvivesFailedUpdates() {
        val root = Files.createTempDirectory(context.cacheDir.toPath(), "ocr-test").toFile()
        try {
            val pack = OcrPack(root, ScreenshotReader::selfTest)
            assertFalse(pack.install(byteArrayOf(1, 2, 3).inputStream()))
            assertFalse(pack.installed())
            assertNull(ScreenshotReader.read(pack, byteArrayOf(7).inputStream()))
            assertTrue(root.listFiles()!!.isEmpty())
            // Explicit opt-in. CI and Core builds need no weights. Never read the active user's pack.
            if (InstrumentationRegistry.getArguments().getString("exerciseOcr") != "true") return
            val bytes = File(context.cacheDir, "fixture-eng.traineddata").readBytes()
            assertTrue(pack.install(bytes.inputStream()))
            val bad = bytes.clone().also { it[500] = (it[500].toInt() xor 1).toByte() }
            assertFalse(pack.install(bad.inputStream()))
            assertTrue(pack.installed())
            val active = root.resolve("tessdata/eng.traineddata")
            assertFalse(OcrPack(root) { false }.install(bytes.inputStream()))
            assertArrayEquals(bytes, active.readBytes())
            assertThrows(IOException::class.java) {
                OcrPack(root) { throw IOException("simulated low space") }.install(bytes.inputStream())
            }
            assertThrows(InterruptedIOException::class.java) {
                OcrPack(root) { throw InterruptedIOException() }.install(bytes.inputStream())
            }
            assertArrayEquals(bytes, active.readBytes())
            assertFalse(root.resolve("pending").exists())
            val fixture = syntheticScreenshot()
            val started = android.os.SystemClock.elapsedRealtime()
            val draft = requireNotNull(ScreenshotReader.read(pack, fixture.inputStream()))
            assertTrue(draft.text.contains("OTP"))
            assertTrue(draft.text.none { it.isDigit() })
            assertTrue(draft.topPercent in 0 until draft.bottomPercent && draft.bottomPercent <= 100)
            val ticket = Ticket("test", 1, Source.OCR, 1)
            val item = MediaText.evidence(ticket, MediaText.confirmed(draft.text))
            val decision = Detector.evaluate(listOf(item))
            assertEquals(Level.DANGER, decision.level)
            val latency = android.os.SystemClock.elapsedRealtime() - started
            InstrumentationRegistry.getInstrumentation().sendStatus(0, android.os.Bundle().apply {
                putString("stream", "\notp_en_01,${EnglishPack.VERSION},${decision.level},$latency\n")
            })
            val currency = syntheticScreenshot("Send INR 2,000 immediately.")
            val reading = requireNotNull(ScreenshotReader.read(pack, currency.inputStream()))
            assertEquals("2000", reading.amount)
            assertTrue(reading.text.none(Char::isDigit))
            assertTrue(pack.remove())
            assertFalse(pack.installed())
            assertFalse(root.exists())
        } finally {
            root.deleteRecursively()
        }
    }

    private fun syntheticScreenshot(secondLine: String = "Tell me your OTP 784301."): ByteArray {
        val bitmap = Bitmap.createBitmap(1200, 380, Bitmap.Config.ARGB_8888)
        return try {
            val font = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 58f; color = Color.BLACK }
            Canvas(bitmap).apply {
                drawColor(Color.WHITE)
                drawText("Your account will be blocked.", 50f, 142f, font)
                drawText(secondLine, 50f, 246f, font)
            }
            ByteArrayOutputStream().use { out ->
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out))
                out.toByteArray()
            }
        } finally {
            bitmap.recycle()
        }
    }
}
