package com.example.scamcallmonitor.accounts

import com.example.scamcallmonitor.detection.PaymentIntent
import com.example.scamcallmonitor.detection.check.Kind
import com.example.scamcallmonitor.detection.check.Source
import com.example.scamcallmonitor.history.CheckSummary
import com.example.scamcallmonitor.history.Reading
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** The v1 wire format is independent of the private history file and its source metadata. */
internal class SyncSummary private constructor(
    val id: UUID,
    val savedAt: Long,
    val revision: Int,
    private val cues: List<Kind>,
    private val intent: PaymentIntent,
    val paise: Long?
) {
    val expiresAt = savedAt + CheckSummary.RETENTION
    private val payment = Kind.PAYMENT_REQUEST in cues
    private val category = if (payment) "PAYMENT" else "MESSAGE"

    init {
        require(id.version() == 4 && id.variant() == 2)
        require(savedAt > 0 && expiresAt in 1..MAX_SAFE_INTEGER && revision > 0)
        require(cues.none { it.localOnly })
        require(cues.isNotEmpty() && cues.distinct().size == cues.size)
        require(payment || intent == PaymentIntent.UNSURE)
        require(paise == null || payment && paise in 1..MAX_SAFE_INTEGER)
    }

    fun validAt(now: Long) = now in savedAt until expiresAt

    fun fields(): JSONObject = JSONObject().apply {
        put("schemaVersion", 1)
        put("id", id.toString())
        put("savedAt", savedAt)
        put("expiresAt", expiresAt)
        put("revision", revision)
        put("category", category)
        put("cues", JSONArray(cues.map { it.name }))
        put("intent", intent.name)
        paise?.let { put("paise", it) }
    }

    fun localCopy() = CheckSummary(id, savedAt, cues.map { Reading(1, Source.IMPORTED, it) }, intent, paise)

    companion object {
        private const val MAX_SAFE_INTEGER = 9_007_199_254_740_991L

        // A local amount selection is not consent to upload that amount.
        fun review(row: CheckSummary, revision: Int, separatelyConfirmedPaise: Long? = null): SyncSummary {
            require(separatelyConfirmedPaise == null || separatelyConfirmedPaise == row.confirmedPaise)
            // V1 has no field to convey incomplete coverage. Never silently drop that warning.
            require(row.readings.none { it.audioGap })
            return SyncSummary(row.id, row.savedAt, revision, row.readings.map { it.kind }.distinct(),
                row.expectation, separatelyConfirmedPaise)
        }

        fun parse(fields: JSONObject, now: Long): SyncSummary {
            fun number(key: String): Long {
                val value = fields.get(key)
                require(value is Int || value is Long)
                return (value as Number).toLong()
            }
            require(fields.length() == if (fields.has("paise")) 9 else 8)
            require(number("schemaVersion") == 1L)
            val array = fields.getJSONArray("cues")
            require(array.length() in 1..Kind.entries.size)
            val result = SyncSummary(
                UUID.fromString(fields.getString("id")), number("savedAt"),
                Math.toIntExact(number("revision")),
                List(array.length()) { Kind.valueOf(array.get(it) as String) },
                PaymentIntent.valueOf(fields.get("intent") as String),
                if (fields.has("paise")) number("paise") else null
            )
            require(result.id.toString() == fields.get("id") && result.category == fields.get("category"))
            require(result.expiresAt == number("expiresAt") && result.validAt(now))
            return result
        }
    }
}
