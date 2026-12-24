package com.example.scamcallmonitor.history

import org.json.JSONObject
import java.util.UUID

internal sealed interface SavedRecord {
    val id: UUID
    val savedAt: Long
    val expiresAt: Long get() = savedAt + CheckSummary.RETENTION
    fun json(): JSONObject

    companion object {
        fun parse(json: JSONObject): SavedRecord {
            // The original v1 array contains only check summaries, with no discriminator.
            if (!json.has("legacyAt")) return CheckSummary.parse(json)
            return ReviewedLegacy(
                UUID.fromString(json.getString("id")), json.getLong("at"),
                LegacyEntry(json.getLong("legacyAt"), IncidentCategory.valueOf(json.getString("category")))
            )
        }
    }
}

internal data class LegacyEntry(val at: Long, val category: IncidentCategory)

/** Older records have no confirmed detector facts. Keep them out of Home and the detector. */
internal data class ReviewedLegacy(
    override val id: UUID,
    override val savedAt: Long,
    val entry: LegacyEntry
) : SavedRecord {
    init {
        require(entry.at > 0 && savedAt in 1..(Long.MAX_VALUE - CheckSummary.RETENTION))
    }

    override fun json() = JSONObject().apply {
        put("id", id.toString())
        put("at", savedAt)
        put("legacyAt", entry.at)
        put("category", entry.category.name)
    }
}
