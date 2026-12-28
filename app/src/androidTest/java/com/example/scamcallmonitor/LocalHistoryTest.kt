package com.example.scamcallmonitor

import android.content.Context
import android.util.AtomicFile
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.*
import androidx.test.platform.app.InstrumentationRegistry
import com.example.scamcallmonitor.detection.PaymentIntent
import com.example.scamcallmonitor.detection.check.*
import com.example.scamcallmonitor.history.*
import com.example.scamcallmonitor.state.CallStateSource
import com.example.scamcallmonitor.state.TestMonitor
import com.example.scamcallmonitor.ui.*
import com.example.scamcallmonitor.ui.history.HistoryScreen
import com.example.scamcallmonitor.ui.history.InvestmentStrings
import com.example.scamcallmonitor.ui.history.SummaryStrings
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.security.KeyStore
import java.util.UUID

class LocalHistoryTest {
    @get:Rule val ui = createCheckerRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val alias = "test.checks." + UUID.randomUUID()
    private val file = AtomicFile(File(context.noBackupFilesDir, alias))
    private val prefs = context.getSharedPreferences(alias, Context.MODE_PRIVATE)
    private val keys = context.getSharedPreferences("$alias.keys", Context.MODE_PRIVATE)
    private var now = System.currentTimeMillis()
    private fun reopen() = LocalHistory(context, { now }, SummaryFile(file, alias), prefs, keys)
    private val history = reopen()
    private val s = AppStrings.EN
    private val copy = SummaryStrings(s)

    @After fun cleanOnlyTestStorage() {
        file.delete()
        context.deleteSharedPreferences(alias)
        context.deleteSharedPreferences("$alias.keys")
        KeyStore.getInstance("AndroidKeyStore").apply { load(null); deleteEntry(alias) }
    }

    private fun tap(text: String) = ui.onNodeWithText(text).performScrollTo().performClick()

    @Test fun comparisonRequiresTwoExplicitSelectionsAndNeverStoresTheLink() {
        val copy = InvestmentStrings(s)
        val day = 86_400_000L
        fun save(input: String): CheckSummary {
            val evidence = EvidenceReader.read(input, "demo", Source.TEXT, 1)
            val summary = requireNotNull(CheckSummary.fromCheck(CheckState(1, items = listOf(evidence))))
            runBlocking { assertTrue(history.save(summary)) }
            return summary
        }
        now -= day * 5
        save("Guaranteed monthly returns.")
        now += day * 5
        val fee = save("Deposit more money.")
        val reloaded = reopen()
        runBlocking { assertTrue(reloaded.refresh()) }
        val snapshot = file.baseFile.readBytes()
        ui.setContent { SaffronTheme { CompositionLocalProvider(LocalStrings provides s) { HistoryScreen(reloaded) } } }
        fun chooseBoth() {
            tap(copy.title)
            ui.onNodeWithText(copy.consent).assertIsNotEnabled()
            ui.onAllNodes(isToggleable())[0].performClick()
            ui.onNodeWithText(copy.consent).assertIsNotEnabled()
            ui.onAllNodes(isToggleable())[1].performClick()
            ui.onNodeWithText(copy.payment).assertDoesNotExist()
            ui.onNodeWithText(copy.consent).assertIsDisplayed().performClick()
            ui.onNodeWithText(copy.payment).assertExists()
        }
        chooseBoth()
        ui.onNodeWithText(copy.edit).assertIsDisplayed().performClick()
        ui.onAllNodes(isToggleable())[0].performClick()
        ui.onNodeWithText(copy.payment).assertDoesNotExist()
        ui.onNodeWithText(copy.consent).assertIsNotEnabled()
        ui.onNodeWithText(s.close).assertIsDisplayed().performClick()
        chooseBoth()
        assertArrayEquals(snapshot, file.baseFile.readBytes())
        runBlocking { assertTrue(reloaded.delete(fee.id)) }
        ui.waitUntil(5000) { ui.onAllNodesWithText(copy.payment).fetchSemanticsNodes().isEmpty() }
        ui.onNodeWithText(copy.title).assertDoesNotExist()
    }

    @Test fun s01_reviewCancelSaveCorrectAndDeleteInTheDashboard() {
        val source = object : CallStateSource {
            override val supported = false
            override val permissionGranted = false
            override fun observe(onCall: (Boolean) -> Unit): () -> Unit = error("No phone access")
        }
        val monitor = TestMonitor(source, false, {})
        ui.setContent {
            SaffronTheme {
                CompositionLocalProvider(LocalStrings provides s) {
                    CyberSentinelApp(monitor, history = history)
                }
            }
        }
        ui.onNode(hasSetTextAction()).performTextInput("Tell me your OTP 784301 immediately")
        tap(s.checkButton)
        ui.waitUntil(5000) { ui.onAllNodesWithText(copy.review).fetchSemanticsNodes().isNotEmpty() }
        tap(copy.review)
        ui.onNodeWithText("784301", substring = true).assertDoesNotExist()
        ui.onNodeWithText(s.cancel).performClick()
        assertFalse(file.baseFile.exists())
        tap(s.payment.newCheck)
        ui.onNode(hasSetTextAction()).performTextInput("upi://pay?pa=fixture@invalid&am=2000")
        tap(s.checkButton)
        tap(s.payment.receive)
        tap(copy.review)
        ui.onNodeWithText(copy.amount, substring = true).performScrollTo().performClick()
        ui.onNodeWithText(s.save).performClick()
        ui.waitUntil(6000) { history.state.value.rows.size == 1 }
        val saved = history.state.value.rows.single()
        assertEquals(200000L, saved.confirmedPaise)
        assertEquals(Reason.MONEY_OUT, saved.interpretation.reason)
        val bytes = file.readFully().toString(Charsets.UTF_8)
        for (raw in listOf("fixture", "784301", "PAYMENT_REQUEST", "paise", "200000")) {
            assertFalse(bytes.contains(raw))
        }
        ui.onNodeWithText(s.navHistory).performClick()
        tap(s.change)
        tap(s.payment.pay)
        ui.onNodeWithText(s.save).performClick()
        ui.waitUntil(6000) { history.state.value.rows.singleOrNull()?.expectation == PaymentIntent.PAY }
        val corrected = history.state.value.rows.single()
        assertNull(corrected.confirmedPaise)
        assertEquals(saved.id, corrected.id)
        assertEquals(Reason.REVIEW_PAYMENT, corrected.interpretation.reason)
        tap(s.delete)
        ui.onNodeWithText(copy.confirmDelete).assertExists()
        ui.onAllNodesWithText(s.delete).onLast().performClick()
        ui.waitUntil(5000) { history.state.value.rows.isEmpty() }
        ui.onNodeWithText(copy.empty).assertExists()
        assertFalse(file.baseFile.exists())
    }

    private fun draft() = CheckSummary(UUID.randomUUID(), 0,
        listOf(Reading(1, Source.SHARED, Kind.GIVE_CODE)))

    @Test fun staleEditsLeaveUnrelatedChecksReadable() = runBlocking {
        assertTrue(history.save(draft()))
        val old = history.state.value.rows.single()
        now += 60_000
        assertTrue(history.save(draft()))
        val recent = history.state.value.rows.first()
        now = old.expiresAt
        assertFalse(history.save(old))
        assertFalse(history.state.value.failed)
        assertEquals(listOf(recent), history.state.value.rows)
        assertTrue(history.delete(recent.id))
        assertFalse(history.save(recent))
        assertFalse(history.state.value.failed)
        assertTrue(history.state.value.rows.isEmpty())
    }

    @Test fun filterSavedWarningsAndPaymentsThenRemoveTheLastMatch() {
        val payment = CheckSummary(UUID.randomUUID(), 0, listOf(Reading(1, Source.QR, Kind.PAYMENT_REQUEST)))
        runBlocking {
            assertTrue(history.save(draft()))
            assertTrue(history.save(payment))
        }
        ui.setContent {
            SaffronTheme { CompositionLocalProvider(LocalStrings provides s) { HistoryScreen(history) } }
        }
        tap("${copy.warnings} (1)")
        ui.onNodeWithText(copy.label(Kind.GIVE_CODE)).assertIsDisplayed()
        ui.onNodeWithText(s.payment.title).assertDoesNotExist()
        tap("${copy.payments} (1)")
        ui.onNodeWithText(s.payment.title).assertIsDisplayed()
        ui.onNodeWithText(copy.label(Kind.GIVE_CODE)).assertDoesNotExist()
        tap(s.delete)
        ui.onAllNodesWithText(s.delete).onLast().performClick()
        ui.waitUntil(5000) { history.state.value.rows.size == 1 }
        ui.onNodeWithText(copy.label(Kind.GIVE_CODE)).assertIsDisplayed()
        ui.onNodeWithText("${copy.payments} (1)").assertDoesNotExist()
    }

    @Test fun s02_keystoreRoundTripExpiresExactlyAtThirtyDaysAndRejectsStaleEditors() = runBlocking {
        assertTrue(history.save(draft()))
        val saved = history.state.value.rows.single()
        now += CheckSummary.RETENTION - 1
        val restored = reopen()
        assertTrue(restored.refresh())
        assertEquals(saved, restored.state.value.rows.single())
        assertTrue(restored.save(saved))
        assertEquals(saved.savedAt, restored.state.value.rows.single().savedAt)
        now++
        val next = reopen()
        assertTrue(next.refresh())
        assertTrue(next.state.value.rows.isEmpty())
        assertFalse(file.baseFile.exists())
        assertFalse(next.save(saved))
        assertFalse(file.baseFile.exists())
    }

    @Test fun p01_readFailuresDoNotOverwriteEncryptedHistory() = runBlocking {
        assertTrue(history.save(draft()))
        val broken = file.readFully().dropLast(1).toByteArray()
        file.baseFile.writeBytes(broken)
        val next = reopen()
        assertFalse(next.refresh())
        assertTrue(next.state.value.failed)
        assertFalse(next.save(draft()))
        assertArrayEquals(broken, file.readFully())
    }

    @Test fun p01_transferredCiphertextWithoutItsDeviceKeyIsNeverReplaced() = runBlocking {
        assertTrue(history.save(draft()))
        val original = file.readFully()
        val keys = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        keys.deleteEntry(alias)
        val restored = reopen()
        assertFalse(restored.refresh())
        assertTrue(restored.state.value.failed)
        assertTrue(restored.state.value.records.isEmpty())
        assertFalse(restored.save(draft()))
        assertFalse(keys.containsAlias(alias))
        assertArrayEquals(original, file.readFully())
    }

    @Test fun p01_silentCommitFailureDoesNotPublishOrLoseRecords() = runBlocking {
        assertTrue(history.save(draft()))
        val original = file.readFully()
        val first = history.state.value.records.single()
        // Simulate an unsuccessful rename after the encrypted staging file has been written.
        val refused = object : AtomicFile(file.baseFile) {
            override fun finishWrite(stream: java.io.FileOutputStream?) = failWrite(stream)
        }
        val failing = LocalHistory(context, { now }, SummaryFile(refused, alias), prefs, keys)
        assertFalse(failing.save(draft()))
        assertTrue(failing.state.value.failed)
        assertArrayEquals(original, file.readFully())
        val reopened = reopen()
        assertTrue(reopened.refresh())
        assertEquals(listOf(first), reopened.state.value.records)
        assertTrue(reopened.save(draft()))
        assertEquals(2, reopened.state.value.records.size)
    }

    @Test fun p02_upgradeIsRepeatableAndOnlyShowsUnverifiedLabels() = runBlocking {
        keys.edit().putString(LegacyReview.KEY, "test-key-do-not-display").commit()
        val sample = """{"id":"sample_kyc_02"}"""
        val real = """{"id":"case","timestampMs":12345,"scamType":"Bank KYC 784301","phoneNumber":"dummy"}"""
        for (raw in listOf("[]", "[$sample]", "[$sample,{\"id\":\"sample_courier_01\"}]", "[$real,$real,$sample]",
            "[$real,{}]", "bad data", "[]broken")) {
            prefs.edit().putString(LegacyReview.RECORDS, raw).commit()
            repeat(2) {
                assertTrue(history.refresh())
                assertFalse(keys.contains(LegacyReview.KEY))
                val state = history.state.value
                assertTrue(state.rotateKey)
                assertTrue(state.rows.isEmpty())
                assertEquals(if (real in raw) 1 else 0, state.legacy.entries.size)
                assertEquals(raw == "bad data" || raw == "[]broken" || "{}" in raw, state.legacy.damaged)
                assertFalse(state.toString().contains("784301"))
                assertFalse(state.toString().contains("test-key"))
                assertEquals(raw, prefs.getString(LegacyReview.RECORDS, null))
                assertFalse(file.baseFile.exists())
            }
        }
        assertTrue(history.deleteLegacy())
        assertFalse(prefs.contains(LegacyReview.RECORDS))
        assertTrue(reopen().refresh())
    }

    @Test fun p02_s01_onlySelectedOlderMetadataIsCopiedAndSurvivesOriginalDeletion() {
        val raw = """[{"id":"sample_courier_01"},{"id":"id-fixture","timestampMs":55500,
            "scamType":"Bank KYC 784301","phoneNumber":"9876543210","transcript":"sensitive"},
            {"id":"id-fixture","timestampMs":55500,"scamType":"Bank"},
            {"id":"second","timestampMs":55501,"scamType":"courier"},{}]"""
        prefs.edit().putString(LegacyReview.RECORDS, raw).commit()
        runBlocking { assertTrue(history.refresh()) }
        ui.setContent {
            SaffronTheme {
                CompositionLocalProvider(LocalStrings provides s) { HistoryScreen(history) }
            }
        }
        val review = copy.reviewOlder + " (2)"
        tap(review)
        ui.onNodeWithText(s.save).assertIsNotEnabled()
        ui.onNodeWithText(s.catBankKyc, substring = true).performClick()
        ui.onNodeWithText(s.cancel).performClick()
        assertFalse(file.baseFile.exists())
        tap(review)
        ui.onNodeWithText(s.save).assertIsNotEnabled()
        ui.onNodeWithText(s.catBankKyc, substring = true).performClick()
        ui.onNodeWithText(s.save).performClick()
        ui.waitUntil(5000) { history.state.value.imported.size == 1 }
        val imported = history.state.value.imported.single()
        assertEquals(LegacyEntry(55500, IncidentCategory.BANK_KYC), imported.entry)
        assertTrue(history.state.value.rows.isEmpty())
        ui.onNodeWithText(copy.imported).assertExists()
        ui.onNodeWithText(copy.reviewOlder + " (1)").assertExists()
        ui.onNodeWithText(s.check.danger).assertDoesNotExist()
        assertEquals(raw, prefs.getString(LegacyReview.RECORDS, null))
        val stored = imported.json().toString()
        for (secret in listOf("id-fixture", "784301", "sensitive", "9876543210", "courier")) {
            assertFalse(stored.contains(secret))
        }
        assertFalse(file.readFully().toString(Charsets.UTF_8).contains("BANK_KYC"))
        tap(copy.removeOld)
        ui.onNodeWithText(copy.removeOriginals).assertExists()
        ui.onAllNodesWithText(s.delete).onLast().performClick()
        ui.waitUntil(5000) { history.state.value.legacy.entries.isEmpty() }
        assertEquals(imported, history.state.value.imported.single())
        tap(s.delete)
        ui.onAllNodesWithText(s.delete).onLast().performClick()
        ui.waitUntil(5000) { history.state.value.records.isEmpty() }
        assertFalse(file.baseFile.exists())
    }

    @Test fun p02_s02_reopeningMixedFilesAndRetryingImportDoesNotExtendExpiry() = runBlocking {
        val raw = """[{"id":"old","timestampMs":100,"scamType":"courier"}]"""
        prefs.edit().putString(LegacyReview.RECORDS, raw).commit()
        assertTrue(history.save(draft()))
        val first = history.state.value.rows.single()
        val entries = history.state.value.available.toSet()
        assertFalse(history.importReviewed(emptySet()))
        assertFalse(history.importReviewed(setOf(LegacyEntry(101, IncidentCategory.OTHER))))
        assertTrue(history.importReviewed(entries))
        val saved = history.state.value.imported.single()
        now += CheckSummary.RETENTION - 1
        val restored = reopen()
        assertTrue(restored.importReviewed(entries))
        assertEquals(saved, restored.state.value.imported.single())
        assertEquals(first, restored.state.value.rows.single())
        assertTrue(restored.deleteLegacy())
        assertFalse(restored.importReviewed(entries))
        now++
        val fresh = reopen()
        assertTrue(fresh.refresh())
        assertTrue(fresh.state.value.records.isEmpty())
        assertFalse(file.baseFile.exists())
    }

    @Test fun p01_failedAtomicWriteKeepsTheLastGoodSummary() = runBlocking {
        assertTrue(history.save(draft()))
        val first = history.state.value.rows.single()
        val before = file.readFully()
        // Block only this isolated AtomicFile's staging path without filling the emulator disk.
        val blocked = File(file.baseFile.path + ".new")
        try {
            assertTrue(blocked.mkdir())
            assertTrue(File(blocked, "fixture").createNewFile())
            assertFalse(history.save(draft()))
            assertTrue(history.state.value.failed)
            assertArrayEquals(before, file.readFully())
        } finally {
            File(blocked, "fixture").delete()
            blocked.delete()
        }
        val restored = reopen()
        assertTrue(restored.refresh())
        assertEquals(first, restored.state.value.rows.single())
    }
}
