/*
 * CyberSentinel: "Is this a scam?" - checks a pasted SMS / WhatsApp message or what a caller said.
 * Uses the exact production rule as live calls (our classifier + keyword safety net), offline.
 * Pure Kotlin so it is unit-testable on the JVM.
 */

package com.example.scamcallmonitor.detection

enum class TextVerdict { SCAM, SUSPICIOUS, SAFE }

data class TextCheckResult(
    val verdict: TextVerdict,
    /** 0..100 */
    val score: Int,
    /** Scam type in English (e.g. "Fake Police / Illegal Parcel Scam"); blank when [TextVerdict.SAFE]. */
    val tactic: String,
    val explanation: String,
    /** Warning signs found in the text (keyword rules). */
    val reasons: List<String>
)

object TextScamChecker {
    const val MAX_CHARS = 20_000
    /** Same floor MonitorStateManager uses before it shows anything at all. */
    const val SUSPICIOUS_FLOOR = 25

    fun check(text: String, classifier: ScamClassifier?): TextCheckResult {
        if (text.isBlank()) return TextCheckResult(TextVerdict.SAFE, 0, "", "", emptyList())
        // A message thread or notes of a call: read it as a conversation, so a request in one
        // sentence is linked to the code / amount / app mentioned in another.
        val rules = ConversationContextAnalyzer.analyze(ConversationContextAnalyzer.splitSentences(text)).result

        if (classifier == null) {
            return TextCheckResult(
                verdict = verdictFor(rules.isScam, rules.score),
                score = rules.score,
                tactic = if (rules.score >= SUSPICIOUS_FLOOR) rules.tactic else "",
                explanation = if (rules.score >= SUSPICIOUS_FLOOR) rules.explanation else "",
                reasons = rules.reasons
            )
        }

        val model = classifier.classify(text)
        val decision = HybridScamDecision.decide(model, rules)
        val verdict = verdictFor(decision.isScam, decision.score)
        if (verdict == TextVerdict.SAFE) return TextCheckResult(verdict, decision.score, "", "", rules.reasons)

        if (decision.source == DecisionSource.KEYWORD_SAFETY_NET) {
            return TextCheckResult(verdict, decision.score, rules.tactic, rules.explanation, rules.reasons)
        }
        val label = if (model.isBenign) {
            model.probabilities.filterKeys { it != ScamClassifier.BENIGN }.maxByOrNull { it.value }?.key.orEmpty()
        } else model.label
        val template = ScamCategoryTemplates.forLabel(label)
        return TextCheckResult(verdict, decision.score, template.tactic, template.explanation, rules.reasons)
    }

    private fun verdictFor(isScam: Boolean, score: Int) = when {
        isScam -> TextVerdict.SCAM
        score >= SUSPICIOUS_FLOOR -> TextVerdict.SUSPICIOUS
        else -> TextVerdict.SAFE
    }
}
