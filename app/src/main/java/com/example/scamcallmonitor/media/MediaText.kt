package com.example.scamcallmonitor.media

import com.example.scamcallmonitor.detection.TextScamChecker
import com.example.scamcallmonitor.detection.check.*

/** Reviewed media can contribute message cues only. A payment requires the separate QR/link flow. */
internal object MediaText {
    private val token = Regex("""\S+""")
    private val spoken = Regex("""(?i)(?<![\p{L}\p{M}])(?:\p{Nd}+|zero|one|two|three|four|five|six|seven|eight|nine|ek|do(?!\s+not\b)|don(?!['’]t)|teen|chaar|char|paanch|panch|chhe|che|chhah|saha|saat|sat|aath|nau|shunya|ज़ीरो|जीरो|वन|टू|थ्री|फोर|फ़ोर|फाइव|फ़ाइव|सिक्स|सेवन|एट|नाइन|शून्य|शुन्य|एक|दो|दोन|तीन|चार|पाँच|पांच|पाच|छह|छः|सहा|सात|आठ|नौ|नऊ)(?![\p{L}\p{M}])""")
    private val scheme = Regex("""(?i)^(?:https?:|upi:|www\.)""")

    fun mask(text: String): String {
        val masked = token.replace(text) { match ->
            val value = match.value
            if ('@' in value || scheme.containsMatchIn(value)) "•••" else value
        }
        // Recognizers can mix words and numeric digits within one sequence.
        val words = spoken.findAll(masked).toList()
        val result = StringBuilder(masked)
        for (index in result.indices) if (result[index].isDigit()) result[index] = '•'
        for ((a, b) in words.zipWithNext()) {
            if (a.value.first().isDigit() && b.value.first().isDigit()) continue
            if (masked.substring(a.range.last + 1, b.range.first).none { it.isLetter() }) {
                for (index in a.range.first..b.range.last) if (result[index] != '\n') result[index] = '•'
            }
        }
        return result.toString()
    }

    // Only fixed enums and offsets can cross back to Home. The editable text dies with the review.
    fun confirmed(text: String, source: Source = Source.OCR): IntArray? = review(text, source)?.facts

    class Review(val facts: IntArray, val recovery: IntArray)

    fun review(text: String, source: Source): Review? {
        if (text.length > TextScamChecker.MAX_CHARS || text.trimStart().startsWith("upi:", true)) return null
        val item = EvidenceReader.message(mask(text), "preview", source, 0)
        if (item.limitation != null || item.payment != null) return null
        val facts = item.facts.flatMap {
            listOf(it.kind.ordinal, it.cue?.ordinal ?: -1, it.range?.first ?: -1, it.range?.last ?: -1)
        }.toIntArray()
        return Review(facts, item.recovery.map { it.ordinal }.toIntArray())
    }

    fun evidence(ticket: Ticket, result: IntArray?, reportedPaise: Long? = null, audioGap: Boolean = false,
                 recovery: IntArray? = null): Evidence {
        require(ticket.source == Source.OCR || ticket.source == Source.RECORDING)
        val id = ticket.itemId
        val failure = Evidence(id, ticket.source, limitation =
            if (ticket.source == Source.OCR) Limitation.SCREENSHOT else Limitation.AUDIO)
        if (result == null || result.isEmpty() || result.size % 4 != 0 || result.size > Kind.entries.size * 4) return failure
        val facts = result.asList().chunked(4).map { (kindIndex, cueIndex, start, end) ->
            val kind = Kind.entries.getOrNull(kindIndex) ?: return failure
            if (kind == Kind.PAYMENT_REQUEST) return failure
            val cue = if (cueIndex == -1) null else Cue.entries.getOrNull(cueIndex) ?: return failure
            val range = if (start == -1 && end == -1) null
                else if (start in 0..end && end < TextScamChecker.MAX_CHARS) start..end else return failure
            Fact(id, ticket.source, kind, ticket.atMs, range, cue = cue)
        }
        if (facts.none { it.kind == Kind.MESSAGE }) return failure
        if (facts.distinctBy { it.kind }.size != facts.size) return failure
        if (recovery != null && recovery.size > Exposure.entries.size) return failure
        val hints = recovery?.map {
            Exposure.entries.getOrNull(it) ?: return failure
        }?.toSet().orEmpty()
        return Evidence(id, ticket.source, facts, reviewedMedia = true, recovery = hints,
            audioGap = audioGap && ticket.source == Source.RECORDING,
            reportedPaise = reportedPaise?.takeIf { ticket.source == Source.OCR && it in 1..9_999_999 })
    }
}

internal sealed interface MediaDraft

/** Only a single explicit, short INR amount is eligible. Other numbers remain masked. */
internal object ScreenshotAmount {
    private val marker = Regex("""(?i)(?:₹|\bINR\b|\bRs\.?)\s*([0-9](?:[0-9,]*[0-9])?(?:\.[0-9]+)?)""")
    private val continuation = Regex("""^[\s\p{Zs}]*(?:[.,/–—-][\s\p{Zs}]*)?\p{Nd}""")
    private val value = Regex("""(?:[0-9]{1,5}|[0-9]{1,2},[0-9]{3})(?:\.[0-9]{1,2})?""")

    fun find(text: String): String? {
        val match = marker.findAll(text).singleOrNull() ?: return null
        val rest = text.substring(match.range.last + 1)
        if (rest.firstOrNull()?.isLetterOrDigit() == true || continuation.containsMatchIn(rest)) return null
        return match.groupValues[1].takeIf { paise(it) != null }?.replace(",", "")
    }

    fun paise(input: String): Long? = input.takeIf { value.matches(it) }?.replace(",", "")
        ?.toBigDecimal()?.movePointRight(2)?.longValueExact()?.takeIf { it > 0 }
}
