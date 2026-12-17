/*
 * CyberSentinel: how a scam developed during a call, as a timeline.
 *
 *   00:12  Fake authority detected     "I am calling from the Mumbai Police cyber cell."   Suspicious
 *   00:38  Threat detected             "Your Aadhaar is linked to an illegal transaction." High risk
 *   01:05  Isolation tactic detected   "Do not disconnect this call or inform your family." Warning
 *   01:32  Financial fraud detected    "Transfer the amount to verify your account."       Critical
 *
 * One event per caller sentence that brought a new warning sign into the call (from
 * [ConversationContextAnalyzer]). Pure Kotlin; the UI translates titles and severities.
 */

package com.example.scamcallmonitor.detection

import com.example.scamcallmonitor.detection.OfflineScamScorer.Category
import org.json.JSONArray
import org.json.JSONObject

enum class TimelineSeverity { SUSPICIOUS, WARNING, HIGH_RISK, CRITICAL }

data class TimelineEvent(
    /** Time since the call started. */
    val offsetMs: Long,
    /** Main sign of this event; decides the title ("Fake authority detected"). */
    val category: Category,
    /** Other signs that appeared in the same sentence. */
    val alsoCategories: List<Category>,
    /** The caller's words. */
    val quote: String,
    /** Request that only makes sense with an earlier part of the call ("read it out to me"). */
    val linked: Boolean
) {
    val severity: TimelineSeverity get() = ScamTimeline.severityOf(category)
}

object ScamTimeline {

    /** Severity of each sign, and the order used to pick an event's main sign (first wins). */
    private val ORDER: List<Pair<Category, TimelineSeverity>> = listOf(
        Category.PAYMENT to TimelineSeverity.CRITICAL,
        Category.OTP_REQUEST to TimelineSeverity.CRITICAL,
        Category.REMOTE_ACCESS to TimelineSeverity.CRITICAL,
        Category.ARREST_THREAT to TimelineSeverity.HIGH_RISK,
        Category.IDENTITY_DOCS to TimelineSeverity.HIGH_RISK,
        Category.SECRECY to TimelineSeverity.WARNING,
        Category.URGENCY to TimelineSeverity.WARNING,
        Category.AUTHORITY to TimelineSeverity.SUSPICIOUS,
        Category.BANK_KYC to TimelineSeverity.SUSPICIOUS,
        Category.COURIER to TimelineSeverity.SUSPICIOUS,
        Category.PRIZE to TimelineSeverity.SUSPICIOUS,
    )
    private val rank = ORDER.withIndex().associate { (i, p) -> p.first to i }
    private val severity = ORDER.toMap()

    const val MAX_QUOTE_CHARS = 160

    fun severityOf(category: Category): TimelineSeverity = severity[category] ?: TimelineSeverity.SUSPICIOUS

    /**
     * @param lines caller sentences in call order with their time since call start.
     */
    fun build(lines: List<Pair<Long, String>>): List<TimelineEvent> {
        val kept = lines.filter { it.second.isNotBlank() }
        val context = ConversationContextAnalyzer.analyze(kept.map { it.second })
        return context.events.mapNotNull { event ->
            val (offset, text) = kept.getOrNull(event.sentenceIndex) ?: return@mapNotNull null
            val sorted = event.categories.sortedBy { rank[it] ?: Int.MAX_VALUE }
            TimelineEvent(
                offsetMs = offset.coerceAtLeast(0),
                category = sorted.first(),
                alsoCategories = sorted.drop(1),
                quote = text.trim().let { if (it.length <= MAX_QUOTE_CHARS) it else it.take(MAX_QUOTE_CHARS - 1).trimEnd() + "…" },
                linked = event.linked
            )
        }
    }

    /** "mm:ss", or "h:mm:ss" for calls over an hour. */
    fun formatOffset(ms: Long): String {
        val total = (ms / 1000).coerceAtLeast(0)
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
    }

    // --- Storage (phone + cloud) ---

    fun toJson(events: List<TimelineEvent>): JSONArray = JSONArray().apply {
        events.forEach { e ->
            put(JSONObject().apply {
                put("t", e.offsetMs)
                put("cat", e.category.name)
                put("also", JSONArray(e.alsoCategories.map { it.name }))
                put("quote", e.quote)
                put("linked", e.linked)
            })
        }
    }

    fun fromJson(array: JSONArray?): List<TimelineEvent> {
        if (array == null) return emptyList()
        return (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            val also = o.optJSONArray("also")
            fromFields(
                o.optLong("t"), o.optString("cat"),
                (0 until (also?.length() ?: 0)).map { also!!.optString(it) },
                o.optString("quote"), o.optBoolean("linked")
            )
        }
    }

    fun toMaps(events: List<TimelineEvent>): List<Map<String, Any>> = events.map { e ->
        mapOf(
            "t" to e.offsetMs,
            "cat" to e.category.name,
            "also" to e.alsoCategories.map { it.name },
            "quote" to e.quote,
            "linked" to e.linked
        )
    }

    fun fromMaps(list: List<*>?): List<TimelineEvent> = list.orEmpty().mapNotNull { item ->
        val m = item as? Map<*, *> ?: return@mapNotNull null
        fromFields(
            (m["t"] as? Number)?.toLong() ?: 0L, m["cat"] as? String ?: "",
            (m["also"] as? List<*>)?.mapNotNull { it as? String }.orEmpty(),
            m["quote"] as? String ?: "", m["linked"] as? Boolean ?: false
        )
    }

    private fun fromFields(t: Long, cat: String, also: List<String>, quote: String, linked: Boolean): TimelineEvent? {
        val category = Category.entries.firstOrNull { it.name == cat } ?: return null
        return TimelineEvent(t, category, also.mapNotNull { a -> Category.entries.firstOrNull { it.name == a } }, quote, linked)
    }
}
