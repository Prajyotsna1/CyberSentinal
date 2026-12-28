package com.example.scamcallmonitor.accounts

import com.example.scamcallmonitor.detection.PaymentIntent
import com.example.scamcallmonitor.detection.check.Kind
import com.example.scamcallmonitor.detection.check.Source
import com.example.scamcallmonitor.history.CheckSummary
import com.example.scamcallmonitor.history.Reading
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.UUID

class SummarySyncTest {
    private fun JSONObject.similar(other: JSONObject) = length() == other.length() &&
        keys().asSequence().all { key -> other.has(key) && get(key).toString() == other.get(key).toString() }

    private val expected = JSONObject(File("../backend/test/summary.json").readText())
    private val row = CheckSummary(UUID.fromString(expected.getString("id")), expected.getLong("savedAt"),
        listOf(Reading(1, Source.QR, Kind.PAYMENT_REQUEST), Reading(2, Source.RECORDING, Kind.URGENCY)),
        PaymentIntent.RECEIVE, 125L)
    private var now = row.savedAt + 1
    private var login: VerifiedSession? = VerifiedSession("owner")
    private val sent = mutableListOf<JSONObject>()
    private val callbacks = mutableListOf<(SyncResult) -> Unit>()
    private var cancellations = 0
    private val sync = SummarySync({ login }, SyncGateway { session, data, complete ->
        assertSame(login, session)
        sent.add(data)
        callbacks.add(complete)
        return@SyncGateway { cancellations++ }
    }, { now })

    private class MemoryJournal : SyncJournal {
        var data: String? = null
        var broken = false
        override fun read() = data?.let { JSONObject(it) }
        override fun replace(state: JSONObject?) {
            if (broken && state != null) error("Storage unavailable")
            data = state?.toString()
        }
    }
    private val journal = MemoryJournal()
    private fun reopen() = SummarySync({ login }, SyncGateway { _, data, complete ->
        sent += data
        callbacks += complete
        return@SyncGateway {}
    }, { now }, journal)

    @Test fun restartNeedsSameVerifiedOwnerAndNewOptInAndKeepsTheRetryLimit() {
        val first = reopen()
        first.enable(1)
        first.review(row, 1, 125)!!.approve()
        first.dispatch(row.id)
        repeat(2) {
            login = VerifiedSession("owner")
            val next = reopen()
            assertTrue(next.states().isEmpty())
            assertFalse(next.dispatch(row.id))
            assertTrue(next.enable(1))
            assertEquals(it + 1, sent.size)
            assertTrue(next.dispatch(row.id))
        }
        assertTrue(sent.all { it.similar(sent.first()) })
        val last = reopen()
        assertTrue(last.enable(1))
        assertEquals(SyncStatus.FAILED, last.status(row.id))
        assertFalse(last.dispatch(row.id))
        assertFalse(journal.data!!.contains("paise"))
        assertFalse(journal.data!!.contains("cues"))
    }

    @Test fun restoredDeletionContainsNoContentAndBlocksRecreation() {
        val a = reopen()
        a.enable(1)
        val upload = a.review(row, 1, 125)!!
        upload.approve()
        a.reviewDeletion(upload.record)!!.approve()
        assertFalse(journal.data!!.contains("paise"))
        assertFalse(journal.data!!.contains("summary"))
        val b = reopen()
        b.enable(1)
        assertNull(b.review(row, 2))
        assertTrue(b.states().single().deletion)
        assertTrue(b.dispatch(row.id))
        assertEquals("delete", sent.single().getString("op"))
        assertEquals(1, b.disable())
        assertNull(journal.data)
        callbacks.single()(SyncResult.ACCEPTED)
        assertNull(journal.data)
    }

    @Test fun expiryConsentAndSwitchEraseTheJournalAndStorageFailureStopsDispatch() {
        fun queued() = reopen().apply {
            enable(1)
            review(row, 1)!!.approve()
        }
        queued()
        login = VerifiedSession("other")
        assertTrue(reopen().enable(1))
        assertNull(journal.data)
        queued()
        assertFalse(reopen().enable(2))
        assertNull(journal.data)
        queued()
        now = row.expiresAt
        assertTrue(reopen().enable(1))
        assertNull(journal.data)
        now = row.savedAt + 1
        val change = queued()
        journal.broken = true
        assertThrows(IllegalStateException::class.java) { change.dispatch(row.id) }
        assertTrue(sent.isEmpty())
        assertThrows(IllegalStateException::class.java) {
            change.reviewDeletion(SyncSummary.review(row, 1))!!.approve()
        }
        assertNull(journal.data)
        assertFalse(change.dispatch(row.id))
    }

    @Test fun cloudListingRequiresCurrentConsentAndRejectsPayloadsOrBackwardCursors() {
        val item = JSONObject().put("id", row.id.toString()).put("revision", 1)
            .put("savedAt", row.savedAt).put("expiresAt", row.expiresAt)
        val result = JSONObject().put("items", JSONArray().put(item)).put("after", JSONObject.NULL)
        assertNull(sync.list(null) { error("Guest listing") })
        sync.enable(1)
        val page = sync.list(null) {
            assertTrue(it.isNull("after"))
            assertEquals("list", it.getString("op"))
            result
        }!!
        assertEquals(row.id, page.items.single().id)
        assertThrows(IllegalArgumentException::class.java) { sync.list(row.id) { result } }
        item.put("raw", "content")
        assertThrows(IllegalArgumentException::class.java) { sync.list(null) { result } }
        assertNull(sync.list(null) { sync.disable(); result })
    }

    @Test fun sharedWireContractDropsSourceAndUsesSeparateAmountConsent() {
        val basic = SyncSummary.review(row, 1)
        assertFalse(basic.fields().has("paise"))
        assertFalse(basic.fields().toString().contains("RECORDING"))
        val confirmed = SyncSummary.review(row, 1, 125L)
        assertTrue(expected.similar(confirmed.fields()))
        val parsed = SyncSummary.parse(expected, now)
        assertTrue(expected.similar(parsed.fields()))
        assertEquals(row.interpretation.reason, parsed.localCopy().interpretation.reason)
        assertTrue(parsed.localCopy().readings.all { it.source == Source.IMPORTED })
        assertEquals(row.expiresAt, parsed.localCopy().expiresAt)
        assertThrows(IllegalArgumentException::class.java) { SyncSummary.review(row, 1, 126) }
        assertThrows(IllegalArgumentException::class.java) { SyncSummary.review(row.copy(savedAt = 0), 1) }
        val incomplete = row.copy(readings = row.readings.map { it.copy(audioGap = it.source == Source.RECORDING) })
        assertThrows(IllegalArgumentException::class.java) { SyncSummary.review(incomplete, 1) }
    }

    @Test fun localScenarioLabelsAreExcludedInBothDirections() {
        for (kind in Kind.entries.filter { it.localOnly }) {
            val local = row.copy(readings = row.readings + Reading(1, Source.TEXT, kind))
            assertThrows(IllegalArgumentException::class.java) { SyncSummary.review(local, 1) }
            val remote = JSONObject(expected.toString())
            remote.getJSONArray("cues").put(kind.name)
            assertThrows(IllegalArgumentException::class.java) { SyncSummary.parse(remote, now) }
        }
    }

    @Test fun noUnknownFieldsCoercionChangedDeadlineOrDuplicateCues() {
        for ((key, value) in listOf("uid" to "another", "paise" to "125", "paise" to 1.5,
            "schemaVersion" to 2, "revision" to 0, "expiresAt" to row.expiresAt + 1,
            "category" to "MESSAGE", "cues" to JSONArray(listOf("PAYMENT_REQUEST", "PAYMENT_REQUEST")))) {
            val fields = JSONObject(expected.toString()).put(key, value)
            assertThrows(IllegalArgumentException::class.java) { SyncSummary.parse(fields, now) }
        }
        for (time in listOf(row.savedAt - 1, row.expiresAt)) {
            assertThrows(IllegalArgumentException::class.java) { SyncSummary.parse(expected, time) }
        }
    }

    @Test fun noGuestOrSignInSideEffectsAndReviewIsBoundToOneGrant() {
        val account = login
        login = null
        assertFalse(sync.enable(1))
        login = account
        assertNull(sync.review(row, 1))
        assertFalse(sync.enable(2))
        assertTrue(sync.enable(1))
        val review = requireNotNull(sync.review(row, 1))
        assertFalse(sync.dispatch(row.id))
        assertTrue(sent.isEmpty())
        sync.disable()
        assertTrue(sync.enable(1))
        assertFalse(review.approve())
        val approved = requireNotNull(sync.review(row, 1))
        assertTrue(approved.approve())
        assertFalse(approved.approve())
        assertTrue(sync.dispatch(row.id))
        assertFalse(sync.dispatch(row.id))
        assertEquals(false, sent.single().get("amountConfirmed"))
        assertFalse(sent.single().getJSONObject("summary").has("paise"))
        login = VerifiedSession("owner")
        assertNull(sync.status(row.id))
        assertEquals(1, cancellations)
        sync.enable(1)
        callbacks.single()(SyncResult.ACCEPTED)
        assertNull(sync.status(row.id))
        assertFalse(sync.dispatch(row.id))
    }

    @Test fun transientRetriesAreBoundedAndIdenticalAndStaleRepliesDoNothing() {
        sync.enable(1)
        assertTrue(sync.review(row, 1, 125)!!.approve())
        repeat(3) {
            assertTrue(sync.dispatch(row.id))
            assertEquals(SyncStatus.PENDING, sync.status(row.id))
            if (it > 0) callbacks.first()(SyncResult.ACCEPTED)
            callbacks.last()(SyncResult.RETRYABLE)
        }
        assertEquals(SyncStatus.FAILED, sync.status(row.id))
        assertFalse(sync.dispatch(row.id))
        assertTrue(sent.all { it.similar(sent.first()) })
        assertTrue(sent.first().getBoolean("amountConfirmed"))
        assertTrue(expected.similar(sent.first().getJSONObject("summary")))
    }

    @Test fun aConflictNeedsReviewAndFreshApprovalDeletionWinsOverAnInFlightEdit() {
        sync.enable(1)
        val first = sync.review(row, 1)!!
        first.approve()
        sync.dispatch(row.id)
        callbacks.last()(SyncResult.ACCEPTED)
        assertEquals(SyncStatus.SYNCED, sync.status(row.id))
        assertNull(sync.review(row, 1))
        sync.review(row, 2)!!.approve()
        sync.dispatch(row.id)
        callbacks.last()(SyncResult.CONFLICT)
        assertEquals(SyncStatus.CONFLICT, sync.status(row.id))
        assertFalse(sync.dispatch(row.id))
        sync.review(row, 3)!!.approve()
        sync.dispatch(row.id)
        val selection = sync.selectImport(row.id, 3)!!
        val removal = sync.reviewDeletion(first.record)!!
        assertTrue(removal.approve())
        assertFalse(removal.approve())
        assertNull(selection.request())
        assertNull(sync.selectImport(row.id, 3))
        assertEquals(1, cancellations)
        callbacks.last()(SyncResult.ACCEPTED)
        assertEquals(SyncStatus.PENDING, sync.status(row.id))
        sync.dispatch(row.id)
        assertEquals("delete", sent.last().getString("op"))
        assertFalse(sent.last().has("summary"))
        assertNull(sync.review(row, 4))
        assertEquals(1, sync.disable())
        assertEquals(2, cancellations)
    }

    @Test fun expiryAccountSwitchAndConsentLossCancelBeforeRetryOrImport() {
        sync.enable(1)
        val selection = sync.selectImport(row.id, 1)!!
        assertEquals("get", selection.request()!!.getString("op"))
        sync.review(row, 1)!!.approve()
        sync.dispatch(row.id)
        callbacks.single()(SyncResult.RETRYABLE)
        login = VerifiedSession("different")
        assertFalse(sync.dispatch(row.id))
        sync.enable(1)
        assertNull(selection.request())
        assertFalse(sync.dispatch(row.id))
        sync.review(row, 1)!!.approve()
        now = row.expiresAt
        assertFalse(sync.dispatch(row.id))
        assertNull(sync.status(row.id))
        assertNull(sync.review(row, 1))
        assertEquals(1, sent.size)
    }
}
