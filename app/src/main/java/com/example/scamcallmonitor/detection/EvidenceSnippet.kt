/*
 * CyberSentinel: picks the transcript lines that best show WHY a call was flagged, for the Threat Log
 * and the incident report. Previously the log stored the call's last line, which is often filler
 * ("Mm-hmm.", "Bye") said after the scam pitch.
 */

package com.example.scamcallmonitor.detection

object EvidenceSnippet {
    private const val MAX_LINES = 3
    private const val MAX_CHARS = 400
    private const val MIN_WORDS = 3

    /**
     * @param callerLines caller transcript lines in call order
     * @return up to [MAX_LINES] most suspicious lines, kept in call order and joined with " … "
     */
    fun build(callerLines: List<String>, classifier: ScamClassifier?): String {
        val candidates = callerLines.withIndex()
            .map { it.index to it.value.trim() }
            .filter { (_, t) -> t.split(Regex("\\s+")).count { w -> w.any(Char::isLetterOrDigit) } >= MIN_WORDS }
        if (candidates.isEmpty()) return callerLines.lastOrNull { it.isNotBlank() }?.trim().orEmpty()

        // Context scores include follow-ups such as "read it out to me" after a code was mentioned,
        // which score 0 on their own. Same filtering as analyze() (trimmed, non-blank lines).
        val nonBlank = callerLines.withIndex().filter { it.value.isNotBlank() }.map { it.index }
        val contextScores = ConversationContextAnalyzer.analyze(callerLines).sentenceScores
        val contextByLine = nonBlank.zip(contextScores).toMap()

        fun suspicion(index: Int, text: String): Int {
            val rules = OfflineScamScorer.score(text).score
            val model = classifier?.classify(text)?.let { if (it.isBenign) 0 else it.riskScore } ?: 0
            return maxOf(rules, model, contextByLine[index] ?: 0)
        }

        val picked = candidates
            .map { (i, t) -> Triple(i, t, suspicion(i, t)) }
            .sortedWith(compareByDescending<Triple<Int, String, Int>> { it.third }.thenByDescending { it.first })
            .take(MAX_LINES)
            .filter { it.third > 0 }
            .ifEmpty { listOf(Triple(candidates.last().first, candidates.last().second, 0)) }
            .sortedBy { it.first }

        val joined = picked.joinToString(" … ") { it.second }
        return if (joined.length <= MAX_CHARS) joined else joined.take(MAX_CHARS - 1).trimEnd() + "…"
    }
}
