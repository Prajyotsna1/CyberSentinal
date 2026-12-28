package com.example.scamcallmonitor

import android.util.AtomicFile
import androidx.test.platform.app.InstrumentationRegistry
import com.example.scamcallmonitor.detection.PaymentIntent
import com.example.scamcallmonitor.detection.check.Kind
import com.example.scamcallmonitor.detection.check.Source
import com.example.scamcallmonitor.history.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.security.KeyStore
import java.util.UUID

/** The same test APK runs on both sides of an in-place upgrade. Never access real history. */
class Build54UpgradeTest {
    @Test fun retainsOnlyTheReviewedFixtureAndItsDeadline() = runBlocking {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val phase = InstrumentationRegistry.getArguments().getString("upgradePhase") ?: "roundtrip"
        require(phase in setOf("before", "after", "roundtrip"))
        val installed = ctx.packageManager.getPackageInfo(ctx.packageName, 0).longVersionCode
        assertEquals(if (phase == "before") 55L else 56L, installed)
        val name = if (phase == "roundtrip") "test56-${UUID.randomUUID()}" else "test56-upgrade"
        val file = AtomicFile(ctx.noBackupFilesDir.resolve(name))
        val prefs = ctx.getSharedPreferences(name, 0)
        fun history() = LocalHistory(ctx, store = SummaryFile(file, name), legacy = prefs, keys = prefs)
        val item = CheckSummary(UUID.fromString("c12d521e-2b08-4599-b50b-d63a42bbdf05"), 0,
            listOf(Reading(1, Source.OCR, Kind.GIVE_CODE), Reading(2, Source.QR, Kind.PAYMENT_REQUEST)),
            PaymentIntent.RECEIVE, 12345L)
        if (phase != "after") {
            assertFalse(file.baseFile.exists())
            val db = history()
            assertTrue(db.save(item))
            val saved = db.state.value.rows.single()
            assertTrue(prefs.edit().putLong("deadline", saved.expiresAt).commit())
            assertFalse(file.baseFile.readBytes().decodeToString().contains("PAYMENT_REQUEST"))
            if (phase == "before") return@runBlocking
        }
        val db = history()
        assertTrue(db.refresh())
        val saved = db.state.value.rows.single()
        assertEquals(item.copy(savedAt = saved.savedAt), saved)
        assertEquals(prefs.getLong("deadline", -1), saved.expiresAt)
        assertTrue(db.delete(saved.id))
        assertFalse(file.baseFile.exists())
        val reopened = history()
        assertTrue(reopened.refresh())
        assertTrue(reopened.state.value.records.isEmpty())
        assertTrue(ctx.deleteSharedPreferences(name))
        KeyStore.getInstance("AndroidKeyStore").apply { load(null); deleteEntry(name) }
        Unit
    }
}
