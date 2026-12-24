package com.example.scamcallmonitor.media

import com.example.scamcallmonitor.detection.check.*
import com.example.scamcallmonitor.history.CheckSummary
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files

class ScreenshotTest {
    private val ticket = Ticket("session", 1, Source.OCR, 4)

    @Test fun m01_signatureAndBoundsRejectUntrustedInputBeforeDiskOrEngine() {
        assertTrue(EnglishPack.trusted())
        val root = Files.createTempDirectory("packs").toFile()
        try {
            val pack = OcrPack(root) { error("untrusted input reached the engine") }
            for (size in listOf(0, EnglishPack.SIZE - 1, EnglishPack.SIZE, EnglishPack.SIZE + 1)) {
                assertFalse(pack.install(ByteArray(size).inputStream()))
                assertTrue(root.listFiles()!!.isEmpty())
            }
            assertThrows(IOException::class.java) {
                pack.install(object : InputStream() {
                    override fun read(): Int = throw IOException()
                })
            }
            File(root, "pending").mkdirs()
            assertFalse(pack.installed())
            assertTrue(root.listFiles()!!.isEmpty())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test fun m03_confirmationCarriesLabelsOnlyAndReevaluatesCorrections() {
        val original = "Your account will be blocked. Tell me your OTP 784301. १२३४ name@example.invalid user@bank one two three"
        val masked = MediaText.mask(original)
        assertTrue(masked.contains("Tell me your OTP"))
        assertFalse(masked.any { it.isDigit() })
        assertFalse(masked.contains('@'))
        assertFalse(masked.contains("one two"))
        fun evaluate(text: String) = MediaText.evidence(ticket, MediaText.confirmed(text))
        val danger = evaluate(masked)
        val summary = requireNotNull(CheckSummary.fromCheck(CheckState(0, items = listOf(danger))))
        assertEquals(Level.DANGER, summary.interpretation.level)
        assertEquals(Source.OCR, summary.readings.first().source)
        val json = summary.json().toString()
        assertEquals(summary, CheckSummary.parse(JSONObject(json)))
        assertFalse(json.contains("784301") || json.contains("Tell me") || json.contains("name@"))
        val fixed = evaluate("Never tell anyone your OTP.")
        assertEquals(Level.NO_CLEAR_WARNING, Detector.evaluate(listOf(fixed)).level)
        assertFalse(fixed.facts.any { it.kind == Kind.GIVE_CODE })
        assertNull(MediaText.confirmed("upi://pay?pa=fixture@invalid&am=100"))
        assertNull(MediaText.confirmed("a".repeat(20_001)))
    }

    @Test fun m02_m03_invalidOrLateResultsContributeNoWarningOrPayment() {
        val payment = intArrayOf(Kind.PAYMENT_REQUEST.ordinal, -1, 0, 10)
        for (data in listOf(null, intArrayOf(), intArrayOf(2), payment, intArrayOf(99, -1, -1, -1))) {
            val item = MediaText.evidence(ticket, data)
            assertEquals(Level.UNABLE, Detector.evaluate(listOf(item)).level)
            assertNull(item.payment)
            assertFalse(item.reviewedMedia)
        }
        var now = 0L
        val session = CheckSession { now }
        val old = requireNotNull(session.begin(Source.OCR))
        now += CheckSession.IDLE_MS
        session.finish(old, MediaText.evidence(old, MediaText.confirmed("Tell me your OTP now.")))
        assertTrue(session.state.value.items.isEmpty())
    }
}
