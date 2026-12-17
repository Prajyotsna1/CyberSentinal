/*
 * CyberSentinel: combines our trained classifier with the keyword engine into one alert decision.
 * Pure Kotlin so the exact production rule is unit-tested against the shipped model.
 */

package com.example.scamcallmonitor.detection

enum class DecisionSource { MODEL, KEYWORD_SAFETY_NET, NONE }

data class HybridDecision(
    /** Red alert. */
    val isScam: Boolean,
    /** 0..100; values >= 50 turn the UI red, so non-scam decisions are capped at [AMBER_CAP]. */
    val score: Int,
    val source: DecisionSource
)

object HybridScamDecision {
    const val AMBER_CAP = 45          // below MonitorStateManager's red threshold (50)
    const val MODEL_RED_RISK = 60     // 1 - P(benign) needed, with a scam class on top
    const val RULES_OVERRIDE = 75     // keyword engine this sure (several red flags) may still go red

    fun decide(model: ClassifierResult, rules: OfflineScoreResult): HybridDecision {
        // risk = 1 - P(benign) spreads over 6 scam classes, so a benign-top result can still show
        // high risk; the model only says "scam" when a scam class is the single most likely one.
        val modelRed = model.riskScore >= MODEL_RED_RISK && !model.isBenign
        // Safety net: the model is trained mostly on English news text, so a strong multi-signal
        // keyword hit (e.g. Hindi "सीबीआई ... गिरफ्तार वारंट ... तुरंत पैसे ट्रांसफर") still raises red.
        val rulesRed = rules.score >= RULES_OVERRIDE

        val modelRisk = if (modelRed) model.riskScore else minOf(model.riskScore, AMBER_CAP)
        val ruleRisk = if (rulesRed) rules.score else minOf(rules.score, AMBER_CAP)
        return HybridDecision(
            isScam = modelRed || rulesRed,
            score = maxOf(modelRisk, ruleRisk),
            source = when {
                modelRed -> DecisionSource.MODEL
                rulesRed -> DecisionSource.KEYWORD_SAFETY_NET
                else -> DecisionSource.NONE
            }
        )
    }
}
