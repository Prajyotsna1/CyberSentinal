package com.example.scamcallmonitor.history

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.util.AtomicFile
import com.example.scamcallmonitor.detection.check.Source
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONTokener
import java.io.File
import java.util.UUID

internal data class LegacyReview(val entries: List<LegacyEntry> = emptyList(), val damaged: Boolean = false) {
    companion object {
        const val RECORDS = "recorded_scam_incidents"
        const val KEY = "gemini_api_key"
        const val ROTATE = "removed_cloud_key"

        // KTX edit returns Unit. Migration must check commit() before reporting success.
        @SuppressLint("UseKtx")
        fun removeKey(prefs: SharedPreferences): Boolean {
            if (prefs.contains(KEY)) {
                check(prefs.edit().remove(KEY).putBoolean(ROTATE, true).commit())
            }
            return prefs.getBoolean(ROTATE, false)
        }

        /** Project only a date and a fixed category. Never invoke legacy sample or sync code. */
        fun inspect(prefs: SharedPreferences): LegacyReview {
            if (!prefs.contains(RECORDS)) return LegacyReview()
            return try {
                val raw = prefs.getString(RECORDS, null) ?: return LegacyReview(damaged = true)
                if (raw.length > 4_000_000) return LegacyReview(damaged = true)
                val input = JSONTokener(raw)
                val array = input.nextValue() as JSONArray
                require(input.nextClean() == '\u0000')
                val seen = mutableSetOf<String>()
                val rows = mutableListOf<LegacyEntry>()
                var damaged = false
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i)
                    val id = item?.opt("id") as? String
                    if (id == "sample_courier_01" || id == "sample_kyc_02") continue
                    val time = item?.opt("timestampMs")
                    val type = item?.opt("scamType") as? String
                    if (id.isNullOrBlank() || type.isNullOrBlank() || (time !is Int && time !is Long) ||
                        (time as Number).toLong() <= 0) {
                        damaged = true
                        continue
                    }
                    if (seen.add(id)) rows += LegacyEntry(time.toLong(), IncidentCategory.of(type))
                }
                LegacyReview(rows.sortedByDescending { it.at }, damaged)
            } catch (_: Exception) {
                LegacyReview(damaged = true)
            } catch (_: StackOverflowError) {
                LegacyReview(damaged = true)
            }
        }
    }
}

internal class SummaryFile(file: AtomicFile, alias: String) {
    private val encrypted = EncryptedFile(file, alias)

    fun read(): List<SavedRecord> {
        val bytes = encrypted.read() ?: return emptyList()
        val data = JSONArray(bytes.toString(Charsets.UTF_8))
        return List(data.length()) { i -> SavedRecord.parse(data.getJSONObject(i)) }
    }

    fun write(rows: List<SavedRecord>) {
        val data = JSONArray()
        rows.forEach { data.put(it.json()) }
        encrypted.write(if (rows.isEmpty()) null else data.toString().toByteArray())
    }
}

internal data class HistoryState(
    val records: List<SavedRecord> = emptyList(),
    val legacy: LegacyReview = LegacyReview(),
    val rotateKey: Boolean = false,
    val failed: Boolean = false,
    val loaded: Boolean = false
) {
    val rows = records.filterIsInstance<CheckSummary>()
    val imported = records.filterIsInstance<ReviewedLegacy>()
    val available = legacy.entries.distinct() - imported.map { it.entry }.toSet()
}

internal class LocalHistory(
    context: Context,
    private val clock: () -> Long = System::currentTimeMillis,
    private val store: SummaryFile = SummaryFile(AtomicFile(File(context.noBackupFilesDir, "checks.v1")), "cs.checks.v1"),
    private val legacy: SharedPreferences = context.getSharedPreferences("cybersentinel_threat_history", Context.MODE_PRIVATE),
    private val keys: SharedPreferences = context.getSharedPreferences("gemini_config_prefs", Context.MODE_PRIVATE)
) {
    private val mutex = Mutex()
    private val current = MutableStateFlow(HistoryState())
    val state = current.asStateFlow()

    suspend fun refresh() = update { it }
    suspend fun delete(id: UUID) = update { rows -> rows.filterNot { it.id == id } }
    // A failed synchronous deletion must be surfaced to the user.
    @SuppressLint("UseKtx")
    suspend fun deleteLegacy() = update { rows ->
        check(legacy.edit().remove(LegacyReview.RECORDS).commit())
        rows
    }

    suspend fun importReviewed(selection: Set<LegacyEntry>): Boolean {
        if (selection.isEmpty()) return false
        var valid = false
        val completed = update { rows ->
            // Revalidate after acquiring the lock. A pending review cannot undo legacy deletion.
            val available = LegacyReview.inspect(legacy).entries.toSet()
            valid = available.containsAll(selection)
            if (!valid) return@update rows
            val alreadySaved = rows.filterIsInstance<ReviewedLegacy>().map { it.entry }.toSet()
            val now = clock()
            val added = (selection - alreadySaved).sortedByDescending { it.at }
                .map { ReviewedLegacy(UUID.randomUUID(), now, it) }
            added + rows
        }
        return completed && valid
    }

    /** Keep the original deadline. A local edit or an earlier import must never be replaced. */
    suspend fun insertReviewedCopy(copy: CheckSummary, stillApproved: () -> Boolean): Boolean {
        if (copy.readings.any { it.source != Source.IMPORTED }) return false
        var inserted = false
        val completed = update { rows ->
            val now = clock()
            if (!stillApproved() || copy.savedAt !in 1..now || copy.expiresAt <= now || rows.any { it.id == copy.id }) return@update rows
            inserted = true
            (rows + copy).sortedByDescending { it.savedAt }
        }
        return completed && inserted
    }

    suspend fun save(reviewed: CheckSummary): Boolean {
        var accepted = false
        val completed = update { rows ->
            val existing = rows.find { it.id == reviewed.id }
            // An expired/deleted editor is stale. The other records are still readable.
            if (existing != null && existing !is CheckSummary) return@update rows
            if (reviewed.savedAt != 0L && existing?.savedAt != reviewed.savedAt) return@update rows
            accepted = true
            val entry = reviewed.copy(savedAt = existing?.savedAt ?: clock())
            (rows.filterNot { it.id == entry.id } + entry).sortedByDescending { it.savedAt }
        }
        return completed && accepted
    }

    private suspend fun update(change: (List<SavedRecord>) -> List<SavedRecord>): Boolean =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                try {
                    val rotate = LegacyReview.removeKey(keys)
                    val records = store.read()
                    val now = clock()
                    val next = change(records.filter { it.expiresAt > now })
                    if (next != records) store.write(next)
                    current.value = HistoryState(next, LegacyReview.inspect(legacy), rotate, loaded = true)
                    true
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    current.value = current.value.copy(records = emptyList(), failed = true, loaded = true)
                    false
                }
            }
        }
}
