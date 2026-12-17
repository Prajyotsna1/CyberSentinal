/*
 * CyberSentinel: the live-call decision, in one place.
 *
 * MonitorStateManager calls this after every caller sentence; the evaluation harness
 * (app/src/test/.../evaluation) calls the very same function on held-out calls, so the reported
 * precision / recall / latency are the app's, not a re-implementation's.
 * Pure Kotlin (no Android APIs).
 */

package com.example.scamcallmonitor.detection

import com.example.scamcallmonitor.detection.OfflineScamScorer.Category

data class LiveVerdict(
    val score: Int,
    /** Red alert. MonitorStateManager also goes red at score >= 50. */
    val isScam: Boolean,
    val tactic: String,
    val reasons: List<String>,
    val explanation: String,
    val urgency: String,
    /** Scam type as a model label (courier, kyc_bank, digital_arrest, ...), "" when unknown. */
    val typeLabel: String,
    val source: DecisionSource,
    val model: ClassifierResult?,
    val context: ConversationContext
)

object LiveCallScorer {

    /** How the caller's words are read. Only [CONTEXT] runs in the app; the others exist for evaluation. */
    enum class Mode {
        /** Rules and model see only the newest sentence. */
        SENTENCE_ONLY,
        /** Before conversation context: rules on the last 12 sentences joined, model on the last 3. */
        RECENT_WINDOW,
        /** Current app: whole-call context rules + model on the last 3 AND the 3 strongest sentences. */
        CONTEXT
    }

    /** Below this nothing is shown (same floor as the "Is this a scam?" checker). */
    const val SHOW_FLOOR = 25

    /**
     * @param callerLines the caller's finished sentences in call order
     * @param partial in-progress words from a streaming engine, if any
     */
    fun score(
        callerLines: List<String>,
        partial: String = "",
        classifier: ScamClassifier?,
        mode: Mode = Mode.CONTEXT
    ): LiveVerdict? {
        val all = (callerLines + partial).filter { it.isNotBlank() }
        if (all.isEmpty()) return null

        val context = ConversationContextAnalyzer.analyze(all)
        val rules: OfflineScoreResult = when (mode) {
            Mode.SENTENCE_ONLY -> OfflineScamScorer.score(all.last())
            Mode.RECENT_WINDOW -> OfflineScamScorer.score(all.takeLast(12).joinToString(" "))
            Mode.CONTEXT -> context.result
        }

        if (classifier == null) {
            return LiveVerdict(
                score = rules.score, isScam = rules.isScam,
                tactic = if (rules.isScam) rules.tactic else "", reasons = rules.reasons,
                explanation = if (rules.isScam) rules.explanation else "", urgency = rules.urgency,
                typeLabel = typeFor(rules.matchedCategories), source = DecisionSource.KEYWORD_SAFETY_NET,
                model = null, context = context
            )
        }

        // The model was trained on 1-3 sentence snippets. In CONTEXT mode it reads the last 3
        // sentences AND the 3 most suspicious sentences from anywhere in the call; the riskier counts.
        val windows = when (mode) {
            Mode.SENTENCE_ONLY -> listOf(all.last())
            Mode.RECENT_WINDOW -> listOf(all.takeLast(3).joinToString(" "))
            Mode.CONTEXT -> listOf(
                all.takeLast(3).joinToString(" "),
                ConversationContextAnalyzer.evidenceWindow(all, context)
            )
        }
        val model = windows.filter { it.isNotBlank() }.distinct()
            .map { classifier.classify(it) }
            .maxBy { if (it.isBenign) -1 else it.riskScore }

        val decision = HybridScamDecision.decide(model, rules)
        val score = decision.score

        if (decision.source == DecisionSource.KEYWORD_SAFETY_NET) {
            return LiveVerdict(
                score = score, isScam = true, tactic = rules.tactic, reasons = rules.reasons,
                explanation = rules.explanation, urgency = rules.urgency,
                typeLabel = typeFor(rules.matchedCategories).ifBlank { scamLabel(model) },
                source = decision.source, model = model, context = context
            )
        }

        val label = scamLabel(model)
        val template = ScamCategoryTemplates.forLabel(label)
        return LiveVerdict(
            score = score,
            isScam = decision.isScam,
            tactic = if (decision.isScam) template.tactic else "",
            // Warning signs are things the caller did (keyword rules); the model's verdict is the score.
            reasons = rules.reasons,
            explanation = if (decision.isScam) template.explanation else "",
            urgency = OfflineScamScorer.urgencyFor(score),
            typeLabel = label,
            source = decision.source,
            model = model,
            context = context
        )
    }

    /** Model's scam type; when "benign" wins but risk is non-trivial, the most likely scam class. */
    private fun scamLabel(model: ClassifierResult): String =
        if (model.isBenign) {
            model.probabilities.filterKeys { it != ScamClassifier.BENIGN }.maxByOrNull { it.value }?.key.orEmpty()
        } else model.label

    /** Scam type implied by keyword signs alone (used when the keyword safety net decides). */
    fun typeFor(cats: Set<Category>): String = when {
        Category.ARREST_THREAT in cats || Category.AUTHORITY in cats -> "digital_arrest"
        Category.PRIZE in cats -> "loan_lottery"
        Category.COURIER in cats -> "courier"
        Category.BANK_KYC in cats || Category.OTP_REQUEST in cats || Category.REMOTE_ACCESS in cats -> "kyc_bank"
        else -> ""
    }
}
