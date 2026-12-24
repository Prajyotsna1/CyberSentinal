package com.example.scamcallmonitor.history

import com.example.scamcallmonitor.detection.PaymentIntent
import com.example.scamcallmonitor.detection.check.*
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Allowlisted labels only. No input strings, spans, payee, raw quote or free-text note. */
internal data class Reading(val item: Int, val source: Source, val kind: Kind, val audioGap: Boolean = false) {
    init {
        require(!audioGap || source == Source.RECORDING)
        require(item in 1..2 && source in setOf(Source.TEXT, Source.QR, Source.SHARED, Source.OCR, Source.RECORDING, Source.IMPORTED))
    }
}

internal data class CheckSummary(
    override val id: UUID,
    override val savedAt: Long,
    val readings: List<Reading>,
    val expectation: PaymentIntent = PaymentIntent.UNSURE,
    val confirmedPaise: Long? = null
) : SavedRecord {
    val hasPayment get() = readings.any { it.kind == Kind.PAYMENT_REQUEST }
    init {
        require(savedAt in 0..(Long.MAX_VALUE - RETENTION))
        require(readings.isNotEmpty() && readings.distinct().size == readings.size)
        require(readings.count { it.kind == Kind.PAYMENT_REQUEST } <= 1)
        require(confirmedPaise == null || (hasPayment && confirmedPaise > 0))
        require(hasPayment || expectation == PaymentIntent.UNSURE)
    }

    // Corrections must not leave a conclusion whose supporting cue was omitted.
    val interpretation: Decision get() = Detector.evaluate(readings.groupBy { it.item }.map { (number, rows) ->
        val key = number.toString()
        Evidence(key, rows.first().source, rows.map { Fact(key, it.source, it.kind, 0) }, audioGap = rows.any { it.audioGap })
    }, expectation)

    fun reviewed(included: Set<Reading>, intent: PaymentIntent, amount: Long?): CheckSummary {
        val keep = readings.filter { it in included }
        val payment = keep.any { it.kind == Kind.PAYMENT_REQUEST }
        return copy(readings = keep, expectation = if (payment) intent else PaymentIntent.UNSURE,
            confirmedPaise = if (payment) amount else null)
    }

    override fun json(): JSONObject = JSONObject().apply {
        put("id", id.toString())
        put("at", savedAt)
        put("intent", expectation.name)
        confirmedPaise?.let { put("paise", it) }
        put("readings", JSONArray().also { array ->
            readings.forEach { row ->
                array.put(JSONArray().put(row.item).put(row.source.name).put(row.kind.name).apply { if (row.audioGap) put(true) })
            }
        })
    }

    companion object {
        const val RETENTION = 30L * 24 * 60 * 60 * 1000

        fun fromCheck(state: CheckState): CheckSummary? {
            if (state.adding || state.running != null || state.decision.level == Level.UNABLE) return null
            if (state.items.any { it.source !in setOf(Source.TEXT, Source.QR, Source.SHARED, Source.OCR, Source.RECORDING) }) return null
            if (state.items.any { it.source in setOf(Source.OCR, Source.RECORDING) && (!it.reviewedMedia || it.facts.any { fact -> !fact.confirmed }) }) return null
            val rows = state.items.flatMapIndexed { index, item ->
                val facts = item.facts.filter { it.confirmed && it.kind != Kind.MESSAGE }
                    .sortedBy { it.range?.first ?: 0 }
                facts.map { Reading(index + 1, item.source, it.kind, item.audioGap) }
                    .ifEmpty { listOf(Reading(index + 1, item.source, Kind.MESSAGE, item.audioGap)) }
            }
            return CheckSummary(UUID.fromString(state.id), 0, rows, state.intent)
        }

        fun parse(record: JSONObject): CheckSummary {
            val rows = record.getJSONArray("readings")
            return CheckSummary(UUID.fromString(record.getString("id")), record.getLong("at"),
                List(rows.length()) { i ->
                    val row = rows.getJSONArray(i)
                    Reading(row.getInt(0), Source.valueOf(row.getString(1)), Kind.valueOf(row.getString(2)), row.optBoolean(3, false))
                }, PaymentIntent.valueOf(record.getString("intent")),
                if (record.has("paise")) record.getLong("paise") else null)
        }
    }
}
