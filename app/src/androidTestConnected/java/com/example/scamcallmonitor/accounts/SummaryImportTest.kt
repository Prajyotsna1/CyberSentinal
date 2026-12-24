package com.example.scamcallmonitor.accounts

import android.content.Context
import android.util.AtomicFile
import androidx.test.platform.app.InstrumentationRegistry
import com.example.scamcallmonitor.detection.check.Kind
import com.example.scamcallmonitor.detection.check.Source
import com.example.scamcallmonitor.history.*
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.security.KeyStore
import java.util.UUID

class SummaryImportTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val alias = "test.sync." + UUID.randomUUID()
    private val file = AtomicFile(File(context.noBackupFilesDir, alias))
    private var now = System.currentTimeMillis()
    private fun reopen() = LocalHistory(context, { now }, SummaryFile(file, alias),
        context.getSharedPreferences(alias, Context.MODE_PRIVATE),
        context.getSharedPreferences("$alias.keys", Context.MODE_PRIVATE))

    @After fun cleanup() {
        file.delete()
        context.deleteSharedPreferences(alias)
        context.deleteSharedPreferences("$alias.keys")
        KeyStore.getInstance("AndroidKeyStore").apply { load(null); deleteEntry(alias) }
    }

    @Test fun approvedQueueSurvivesReopenEncryptedAndIsRemovedOnSignOut() {
        val row = CheckSummary(UUID.randomUUID(), now - 10_000, listOf(Reading(1, Source.TEXT, Kind.SHARE_SCREEN)))
        val session = VerifiedSession("test-owner")
        val owner = "queue.$alias"
        val path = File(context.noBackupFilesDir, owner)
        fun open() = SummarySync({ session }, SyncGateway { _, _, _ -> error("Unexpected request") },
            { now }, EncryptedSyncJournal(context, owner))
        try {
            val first = open()
            assertTrue(first.enable(1))
            assertFalse(path.exists())
            assertTrue(first.review(row, 1)!!.approve())
            val encrypted = path.readBytes().decodeToString()
            for (value in listOf("SHARE_SCREEN", row.id.toString(), session.uid)) {
                assertFalse(encrypted.contains(value))
            }
            val next = open()
            assertTrue(next.enable(1))
            assertEquals(SyncStatus.PENDING, next.status(row.id))
            next.disable()
            assertFalse(path.exists())
        } finally {
            AtomicFile(path).delete()
            KeyStore.getInstance("AndroidKeyStore").apply { load(null); deleteEntry(owner) }
        }
    }

    @Test fun importRequiresAnExplicitCurrentSelectionAndPreservesTheOriginalDeadline() = runBlocking {
        val row = CheckSummary(UUID.randomUUID(), now - 10_000, listOf(Reading(1, Source.TEXT, Kind.SHARE_SCREEN)))
        val preview = SyncSummary.review(row, 2)
        val fields = preview.fields()
        var login = VerifiedSession("one")
        val sync = SummarySync({ login }, SyncGateway { _, _, _ -> error("Unexpected upload") }, { now })
        val history = reopen()
        assertNull(sync.selectImport(row.id, 2))
        sync.enable(1)
        val stale = sync.selectImport(row.id, 2)!!
        login = VerifiedSession("two")
        assertFalse(stale.confirm(preview, fields, history))
        sync.enable(1)
        assertFalse(sync.selectImport(row.id, 1)!!.confirm(preview, fields, history))
        assertFalse(sync.selectImport(UUID.randomUUID(), 2)!!.confirm(preview, fields, history))
        val chosen = sync.selectImport(row.id, 2)!!
        assertFalse(chosen.confirm(preview, preview.fields().put("raw", "extra"), history))
        assertFalse(file.baseFile.exists())
        val changed = row.copy(readings = listOf(Reading(1, Source.TEXT, Kind.PROTECTIVE)))
        assertFalse(chosen.confirm(preview, SyncSummary.review(changed, 2).fields(), history))
        val later = row.copy(savedAt = row.savedAt + 100)
        assertFalse(chosen.confirm(preview, SyncSummary.review(later, 2).fields(), history))
        assertFalse(chosen.confirm(SyncSummary.review(row, 1), fields, history))
        assertFalse(file.baseFile.exists())
        assertTrue(chosen.confirm(preview, fields, history))
        val bytes = String(file.readFully(), Charsets.UTF_8)
        assertFalse(bytes.contains("SHARE_SCREEN") || bytes.contains(row.id.toString()))
        val copy = history.state.value.rows.single()
        assertEquals(Source.IMPORTED, copy.readings.single().source)
        assertEquals(row.expiresAt, copy.expiresAt)
        val edit = copy.copy(readings = listOf(Reading(1, Source.IMPORTED, Kind.PROTECTIVE)))
        assertTrue(history.save(edit))
        assertFalse(chosen.confirm(preview, fields, history))
        sync.disable()
        val offline = reopen()
        assertTrue(offline.refresh())
        assertEquals(edit, offline.state.value.rows.single())
        now = row.expiresAt
        assertTrue(offline.refresh())
        assertTrue(offline.state.value.rows.isEmpty())
        assertFalse(file.baseFile.exists())
        sync.enable(1)
        assertFalse(sync.selectImport(row.id, 2)!!.confirm(preview, fields, offline))
    }
}
