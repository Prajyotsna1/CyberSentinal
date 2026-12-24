package com.example.scamcallmonitor.accounts

import com.example.scamcallmonitor.history.CheckSummary
import com.example.scamcallmonitor.history.LocalHistory
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Renew the session object at every sign-in, including a return to the same account. */
internal class VerifiedSession(val uid: String) {
    init { require(uid.isNotBlank()) }
}

internal enum class SyncStatus { PENDING, SYNCED, CONFLICT, FAILED }
internal enum class SyncResult { ACCEPTED, CONFLICT, RETRYABLE, FAILED }

/** Bind the request to this exact login. Enqueue without blocking and return a cancellation hook. */
internal fun interface SyncGateway {
    fun start(session: VerifiedSession, request: JSONObject, complete: (SyncResult) -> Unit): () -> Unit
}

/**
 * Connected only. No startup registration, automatic scans of history or persistent account cache.
 * With a journal, enable only after explicit consent from a verified login. Recovery
 * restores the review list, never starts a request. Use a single background owner.
 */
internal class SummarySync(
    private val verifiedSession: () -> VerifiedSession?,
    private val gateway: SyncGateway,
    private val clock: () -> Long = System::currentTimeMillis,
    private val journal: SyncJournal? = null
) {
    private class Grant(val session: VerifiedSession)
    private class Entry(
        val id: UUID, val savedAt: Long, val revision: Int, val deletion: Boolean, var payload: SyncSummary?,
        val operation: UUID = UUID.randomUUID(), var attempts: Int = 0, var status: SyncStatus = SyncStatus.PENDING
    ) {
        constructor(record: SyncSummary, deletion: Boolean) : this(
            record.id, record.savedAt, record.revision, deletion, record.takeUnless { deletion }
        )
        val expiresAt = savedAt + CheckSummary.RETENTION
        fun snapshot() = JSONObject().apply {
            put("id", id.toString())
            put("savedAt", savedAt)
            put("revision", revision)
            put("deletion", deletion)
            put("operation", operation.toString())
            put("attempts", attempts)
            put("status", status.name)
            payload?.let { put("summary", it.fields()) }
        }

        var running = false
        var cancel: (() -> Unit)? = null

        fun request() = JSONObject().apply {
            put("consentVersion", CONSENT)
            put("operationId", operation.toString())
            if (deletion) {
                put("op", "delete")
                put("id", id.toString())
                put("savedAt", savedAt)
                put("expiresAt", expiresAt)
            } else {
                put("op", "put")
                val summary = requireNotNull(payload)
                put("amountConfirmed", summary.paise != null)
                put("summary", summary.fields())
            }
        }
    }

    private val queue = mutableMapOf<UUID, Entry>()
    private var grant: Grant? = null

    private fun persist() {
        val store = journal ?: return
        store.replace(if (queue.isEmpty()) null else JSONObject().apply {
            put("version", CONSENT)
            put("owner", requireNotNull(grant).session.uid)
            put("entries", JSONArray(queue.values.map { it.snapshot() }))
        })
    }

    private fun restore(session: VerifiedSession) {
        val stored = journal?.read() ?: return
        if (stored.get("owner") != session.uid || stored.get("version") != CONSENT) {
            journal.replace(null)
            return
        }
        val rows = stored.getJSONArray("entries")
        require(rows.length() <= LIMIT)
        val now = clock()
        for (i in 0 until rows.length()) {
            val row = rows.getJSONObject(i)
            val savedAt = row.getLong("savedAt")
            if (savedAt <= 0 || now !in savedAt until savedAt + CheckSummary.RETENTION) continue
            val record = row.optJSONObject("summary")?.let { SyncSummary.parse(it, now) }
            val entry = Entry(UUID.fromString(row.getString("id")), savedAt, row.getInt("revision"),
                row.get("deletion") as Boolean, record, UUID.fromString(row.getString("operation")),
                row.getInt("attempts"), SyncStatus.valueOf(row.getString("status")))
            require(entry.attempts in 0..MAX_ATTEMPTS && entry.revision > 0)
            require(listOf(entry.id, entry.operation).all { it.version() == 4 && it.variant() == 2 })
            require((record != null) == (!entry.deletion && entry.status == SyncStatus.PENDING))
            require(record == null || record.id == entry.id && record.savedAt == savedAt &&
                record.revision == entry.revision)
            // Consume an interrupted attempt, including one that may already have committed.
            if (entry.attempts == MAX_ATTEMPTS && entry.status == SyncStatus.PENDING) {
                entry.status = SyncStatus.FAILED
                entry.payload = null
            }
            require(queue.put(entry.id, entry) == null)
        }
        persist()
    }

    @Synchronized
    fun enable(consentVersion: Int): Boolean {
        if (consentVersion != CONSENT) {
            disable()
            return false
        }
        val session = verifiedSession()
        if (session == null) {
            disable()
            return false
        }
        if (session === grant?.session) return true
        if (grant != null) disable()
        grant = Grant(session)
        try {
            restore(session)
        } catch (error: Exception) {
            queue.clear()
            grant = null
            throw error
        }
        return true
    }

    /** Call also on sign-out, verification loss or account switch. Report unconfirmed deletions. */
    @Synchronized
    fun disable(): Int {
        grant = null
        val old = queue.values.toList()
        queue.clear()
        old.forEach { it.cancel?.invoke() }
        journal?.replace(null)
        return old.count { it.deletion && it.status != SyncStatus.SYNCED }
    }

    private fun active(): Grant? {
        val current = grant ?: return null
        if (current.session !== verifiedSession()) {
            disable()
            return null
        }
        val now = clock()
        val expired = queue.values.filterNot { now in it.savedAt until it.expiresAt }
        expired.forEach { queue.remove(it.id) }
        expired.forEach { it.cancel?.invoke() }
        if (expired.isNotEmpty()) persist()
        return current
    }

    private fun enqueue(entry: Entry): Boolean {
        if (entry.id !in queue && queue.size >= LIMIT) return false
        val old = queue.put(entry.id, entry)
        old?.cancel?.invoke()
        try {
            persist()
        } catch (error: Exception) {
            // A failed delete must never leave an earlier edit eligible for dispatch.
            disable()
            throw error
        }
        return true
    }

    data class State(val id: UUID, val revision: Int, val status: SyncStatus, val deletion: Boolean)

    @Synchronized
    fun states(): List<State> = active()?.let {
        queue.values.map { State(it.id, it.revision, it.status, it.deletion) }
    }.orEmpty()

    /** The UI shows fields() before invoking approve. A stale review cannot cross opt-ins. */
    inner class Review internal constructor(val record: SyncSummary, private val approveCurrent: () -> Boolean) {
        fun approve() = approveCurrent()
    }

    @Synchronized
    fun review(row: CheckSummary, revision: Int, separatelyConfirmedPaise: Long? = null): Review? {
        val current = active() ?: return null
        val record = SyncSummary.review(row, revision, separatelyConfirmedPaise)
        if (!record.validAt(clock())) return null
        val previous = queue[record.id]
        if (previous?.deletion == true || previous?.status == SyncStatus.PENDING) return null
        if (previous != null && previous.savedAt != record.savedAt) return null
        if (previous?.status == SyncStatus.SYNCED && revision != previous.revision + 1) return null
        return Review(record) {
            synchronized(this) {
                if (active() !== current || queue[record.id] !== previous || !record.validAt(clock())) false
                else enqueue(Entry(record, deletion = false))
            }
        }
    }

    /** Only a separate, explicit cloud deletion may supersede an approved upload. */
    @Synchronized
    fun reviewDeletion(record: SyncSummary): Review? {
        val current = active() ?: return null
        val previous = queue[record.id]
        if (!record.validAt(clock()) || previous?.deletion == true && previous.status != SyncStatus.FAILED ||
            previous != null && previous.savedAt != record.savedAt) return null
        return Review(record) {
            synchronized(this) {
                if (active() !== current || queue[record.id] !== previous || !record.validAt(clock())) false
                else enqueue(Entry(record, deletion = true))
            }
        }
    }

    @Synchronized
    fun status(id: UUID): SyncStatus? = active()?.let { queue[id]?.status }

    /** One attempt per invocation. Offline callers can invoke this again when connectivity returns. */
    @Synchronized
    fun dispatch(id: UUID): Boolean {
        val current = active() ?: return false
        val entry = queue[id] ?: return false
        if (entry.running || entry.status != SyncStatus.PENDING) return false
        val attempt = ++entry.attempts
        try {
            persist() // Durable attempt count before network I/O.
        } catch (error: Exception) {
            entry.attempts--
            throw error
        }
        if (active() !== current || queue[id] !== entry) return false
        entry.running = true
        fun finish(result: SyncResult) = synchronized(this) {
            if (active() === current && queue[id] === entry && entry.attempts == attempt && entry.running) {
                entry.running = false
                entry.cancel = null
                entry.status = when (result) {
                    SyncResult.ACCEPTED -> SyncStatus.SYNCED
                    SyncResult.CONFLICT -> SyncStatus.CONFLICT
                    SyncResult.RETRYABLE -> if (attempt < MAX_ATTEMPTS) SyncStatus.PENDING else SyncStatus.FAILED
                    SyncResult.FAILED -> SyncStatus.FAILED
                }
                if (entry.status != SyncStatus.PENDING) entry.payload = null
                persist()
            }
        }
        try {
            val cancel = gateway.start(current.session, entry.request(), ::finish)
            if (entry.running) entry.cancel = cancel
        } catch (error: Exception) {
            if (!entry.running) throw error
            finish(SyncResult.FAILED)
        }
        return true
    }

    data class Listed(val id: UUID, val savedAt: Long, val revision: Int)
    data class Page(val items: List<Listed>, val after: UUID?)

    /** A page contains only identifiers and dates. No payload reads until selection. */
    fun list(after: UUID?, fetch: (JSONObject) -> JSONObject): Page? {
        val current = synchronized(this) { active() } ?: return null
        val reply = fetch(JSONObject().put("op", "list").put("consentVersion", CONSENT)
            .put("after", after?.toString() ?: JSONObject.NULL))
        return synchronized(this) {
            if (active() !== current) return null
            require(reply.length() == 2 && reply.has("after"))
            val rows = reply.getJSONArray("items")
            require(rows.length() <= 25)
            fun key(value: Any) = UUID.fromString(value as String).also {
                require(it.toString() == value && it.version() == 4 && it.variant() == 2)
            }
            val now = clock()
            var previous = after?.toString().orEmpty()
            val items = buildList {
                for (i in 0 until rows.length()) {
                    val row = rows.getJSONObject(i)
                    require(row.length() == 4)
                    val id = key(row.get("id"))
                    require(id.toString() > previous)
                    previous = id.toString()
                    val saved = row.get("savedAt") as Long
                    val revision = row.get("revision") as Int
                    require(revision > 0 && saved > 0 && row.get("expiresAt") == saved + CheckSummary.RETENTION)
                    if (now in saved until saved + CheckSummary.RETENTION && queue[id]?.deletion != true)
                        add(Listed(id, saved, revision))
                }
            }
            val cursor = if (reply.isNull("after")) null else key(reply.get("after"))
            if (cursor != null) require(cursor.toString() >= previous && cursor != after)
            Page(items, cursor)
        }
    }

    /** Bind selection to one login and one listed revision before fetching any details. */
    @Synchronized
    fun selectImport(id: UUID, revision: Int): ImportSelection? {
        val current = active() ?: return null
        if (id.version() != 4 || id.variant() != 2 || revision < 1 || queue[id]?.deletion == true) return null
        return ImportSelection(id, revision) {
            synchronized(this) { active() === current && queue[id]?.deletion != true }
        }
    }

    inner class ImportSelection internal constructor(
        private val id: UUID, private val revision: Int, private val authorized: () -> Boolean
    ) {
        fun request(): JSONObject? = if (!authorized()) null else JSONObject().apply {
            put("op", "get")
            put("consentVersion", CONSENT)
            put("id", id.toString())
        }

        suspend fun confirm(preview: SyncSummary, fields: JSONObject, history: LocalHistory): Boolean {
            if (!authorized()) return false
            val record = try { SyncSummary.parse(fields, clock()) } catch (_: Exception) { return false }
            if (record.id != id || record.revision != revision || preview.revision != revision) return false
            // Pin every reviewed field, including optional amount and original expiry.
            val copy = preview.localCopy()
            if (record.localCopy() != copy) return false
            return history.insertReviewedCopy(copy, authorized)
        }
    }

    companion object {
        const val CONSENT = 1
        private const val MAX_ATTEMPTS = 3
        private const val LIMIT = 128
    }
}
