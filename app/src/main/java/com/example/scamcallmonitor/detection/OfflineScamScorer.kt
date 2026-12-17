/*
 * CyberSentinel: On-device offline scam scorer.
 *
 * A transparent rule/keyword-weight model that runs with zero network access. It understands
 * English, romanised Hindi (Hinglish) and Devanagari Hindi/Marathi scam vocabulary.
 *
 * Scoring model:
 *   - Each red-flag category has a weight w in (0, 1) = "probability this signal alone means scam".
 *   - Matched categories are combined as a noisy-OR:  P(scam) = 1 - Π(1 - w_i)
 *     so independent signals reinforce each other but the score saturates below 100.
 *   - A few high-risk combinations (e.g. courier story + OTP request) add a bonus.
 *
 * Gemini remains the "enhanced mode" when online; this engine is the always-available baseline.
 * Pure Kotlin (no Android APIs) so it is unit-testable on the JVM.
 */

package com.example.scamcallmonitor.detection

import kotlin.math.roundToInt

data class OfflineScoreResult(
    val score: Int,
    val tactic: String,
    val reasons: List<String>,
    val explanation: String,
    val urgency: String,
    val matchedCategories: Set<OfflineScamScorer.Category>
) {
    val isScam: Boolean get() = score >= OfflineScamScorer.SCAM_THRESHOLD
}

object OfflineScamScorer {

    /** Score at/above which a transcript is classified as a scam. */
    const val SCAM_THRESHOLD = 60

    enum class Category(val weight: Double, val label: String) {
        OTP_REQUEST(0.60, "Asks for OTP / PIN / CVV"),
        REMOTE_ACCESS(0.55, "Asks to install screen-sharing app"),
        AUTHORITY(0.35, "Impersonates police / govt authority"),
        ARREST_THREAT(0.45, "Threatens arrest or legal action"),
        BANK_KYC(0.30, "Bank / KYC / account-block pretext"),
        PAYMENT(0.30, "Demands payment or money transfer"),
        SECRECY(0.30, "Tells you to keep it secret"),
        PRIZE(0.30, "Lottery / prize / refund bait"),
        COURIER(0.20, "Courier / parcel pretext"),
        URGENCY(0.20, "Creates time pressure"),
        IDENTITY_DOCS(0.20, "Asks for Aadhaar / PAN details"),
    }

    private class Rule(val category: Category, val pattern: Regex)

    // ASCII words use \b boundaries; Devanagari terms are matched as plain substrings because
    // \b does not treat Devanagari combining marks as word characters.
    private fun en(vararg alternatives: String) =
        Regex("\\b(?:${alternatives.joinToString("|")})\\b", RegexOption.IGNORE_CASE)

    private fun deva(vararg alternatives: String) = Regex(alternatives.joinToString("|"))

    private val rules: List<Rule> = listOf(
        // --- OTP / credential harvesting ---
        Rule(Category.OTP_REQUEST, en(
            "otp", "one[- ]time password", "verification code", "security code", "cvv", "upi pin",
            "atm pin", "mpin", "(?:share|tell|read|give|send)(?: me)?(?: the| your| that)? (?:\\d[- ])?(?:digit )?(?:code|pin)",
            "code (?:bata|batao|bataiye|boliye|bolo)", "pin (?:bata|batao|bataiye)",
            "code (?:aaya|aya) hoga", "message (?:mein|me) (?:jo )?code"
        )),
        Rule(Category.OTP_REQUEST, deva("ओटीपी", "कोड बता", "पिन बता", "कोड सांगा", "ओटीपी सांगा", "सीवीवी")),

        // --- Remote access ---
        Rule(Category.REMOTE_ACCESS, en(
            "anydesk", "any desk", "teamviewer", "team viewer", "quick ?support", "rustdesk",
            "screen ?shar(?:e|ing)", "install (?:this|the|an|one) app", "download (?:this|the|an|one) app", "apk"
        )),

        // --- Authority impersonation ---
        Rule(Category.AUTHORITY, en(
            "police", "cbi", "crime branch", "cyber cell", "customs", "narcotics", "ncb", "ed officer",
            "enforcement directorate", "income tax", "trai", "rbi officer", "mumbai police", "inspector",
            "judge", "court"
        )),
        Rule(Category.AUTHORITY, deva("पुलिस", "सीबीआई", "कस्टम", "पोलीस", "न्यायालय", "कोर्ट")),

        Rule(Category.ARREST_THREAT, en(
            "digital arrest", "arrest warrant", "arrested", "arrest", "fir", "case (?:filed|registered)",
            "legal action", "jail", "money laundering", "drugs? (?:found|in your)", "illegal parcel",
            "illegal (?:items?|substances?|goods|transactions?|activit(?:y|ies))", "prohibited items?", "contraband", "narcotics found",
            "giraftar", "giraftaar"
        )),
        // Courier-company IVR opener of the digital-arrest scam: "press 1 to talk to the officer".
        Rule(Category.AUTHORITY, en(
            "(?:talk|speak) to (?:the )?(?:customs |investigating |police |cbi )?officer",
            "press (?:1|one|9|nine) to (?:talk|speak) to (?:the )?(?:customs |police )?officer"
        )),
        Rule(Category.ARREST_THREAT, deva("गिरफ्तार", "गिरफ़्तार", "अटक", "जेल", "डिजिटल अरेस्ट")),

        // --- Banking / KYC ---
        Rule(Category.BANK_KYC, en(
            "kyc", "account (?:will be |is |has been )?(?:blocked|suspended|frozen|freeze|closed|deactivated)",
            "card (?:will be |is |has been )?(?:blocked|deactivated)", "sim (?:will be )?(?:blocked|deactivated)",
            "khata band", "account band", "bank (?:se|from) (?:bol|call)"
        )),
        Rule(Category.BANK_KYC, deva("केवाईसी", "खाता बंद", "अकाउंट बंद", "खाते बंद")),

        Rule(Category.IDENTITY_DOCS, en("aadhaar", "aadhar", "pan card", "pan number", "date of birth"),),
        Rule(Category.IDENTITY_DOCS, deva("आधार", "पैन कार्ड")),

        // --- Payment ---
        Rule(Category.PAYMENT, en(
            "transfer (?:the )?(?:money|amount|funds)", "pay (?:a |the )?(?:fee|fine|charge|penalty)",
            "processing fee", "security deposit", "refundable deposit", "gift card", "google pay karo",
            "paise? (?:bhejo|bhejiye|transfer)", "scan (?:this|the) qr", "safe account", "verification amount"
        )),
        Rule(Category.PAYMENT, deva("पैसे भेज", "पैसे ट्रांसफर", "पैसे पाठवा", "शुल्क")),

        // --- Secrecy ---
        Rule(Category.SECRECY, en(
            "don'?t tell (?:anyone|anybody|your family)", "do not tell (?:anyone|anybody|your family)",
            "keep (?:this|it) (?:secret|confidential)", "don'?t disconnect", "do not disconnect",
            "stay on the (?:line|call)", "kisi ko (?:mat|na) (?:batana|bataiye|bolna)", "call mat kaatna"
        )),
        Rule(Category.SECRECY, deva("किसी को मत बता", "किसी को न बता", "कोणालाही सांगू नका", "फोन मत काट")),

        // --- Prize / refund bait ---
        Rule(Category.PRIZE, en(
            "lottery", "you (?:have )?won", "prize", "lucky draw", "kbc", "cashback", "refund", "reward points",
            "jackpot", "inaam"
        )),
        Rule(Category.PRIZE, deva("लॉटरी", "इनाम", "बक्षीस", "रिफंड")),

        // --- Courier pretext ---
        Rule(Category.COURIER, en("courier", "parcel", "fedex", "dhl", "blue dart", "shipment", "package", "delivery")),
        Rule(Category.COURIER, deva("कूरियर", "पार्सल", "डिलीवरी")),

        // --- Urgency ---
        Rule(Category.URGENCY, en(
            "immediately", "urgent(?:ly)?", "right now", "within \\d+ (?:minutes?|hours?|mins?)", "last chance",
            "jaldi", "abhi ke abhi", "turant", "fauran", "today itself", "before it'?s too late"
        )),
        Rule(Category.URGENCY, deva("तुरंत", "जल्दी", "अभी के अभी", "लगेच", "ताबडतोब")),
    )

    /**
     * Phrases that *mention* an OTP in a protective way (bank IVRs, SMS footers). They are stripped
     * before matching so "never share your OTP" does not count as an OTP request.
     */
    private val safetyPhrases = Regex(
        "(?:never|do not|don'?t|not to) (?:share|disclose|tell)[^.!?]{0,30}(?:otp|pin|cvv|code|password)" +
            "|(?:otp|pin|cvv)[^.!?]{0,20}(?:kisi ko|anyone)[^.!?]{0,10}(?:mat|na|not)" +
            "|ओटीपी किसी को न|ओटीपी किसी को मत|ओटीपी कोणालाही",
        RegexOption.IGNORE_CASE
    )

    /** Lower-cased text with protective OTP mentions ("never share your OTP") removed. */
    fun stripSafetyPhrases(text: String): String = safetyPhrases.replace(text.lowercase(), " ")

    /**
     * Noisy-OR of the category weights plus bonuses for high-risk combinations, as a 0-99 score.
     * Shared with [ConversationContextAnalyzer], which collects categories across a whole call.
     */
    fun scoreCategories(cats: Set<Category>): Int {
        if (cats.isEmpty()) return 0
        var notScam = 1.0
        cats.forEach { notScam *= (1.0 - it.weight) }
        var probability = 1.0 - notScam
        // High-risk combinations seen in real Indian fraud scripts.
        if (Category.OTP_REQUEST in cats && (Category.COURIER in cats || Category.BANK_KYC in cats)) probability += 0.08
        if (Category.AUTHORITY in cats && Category.ARREST_THREAT in cats) probability += 0.15
        // Advance-fee fraud: "you won a prize, pay a fee to claim it".
        if (Category.PRIZE in cats && Category.PAYMENT in cats) probability += 0.12
        if (Category.AUTHORITY in cats && Category.PAYMENT in cats) probability += 0.08
        if (Category.SECRECY in cats && cats.size >= 2) probability += 0.05
        return (probability.coerceIn(0.0, 0.99) * 100).roundToInt()
    }

    fun urgencyFor(score: Int): String = when {
        score >= 75 -> "HIGH"
        score >= 45 -> "MEDIUM"
        else -> "LOW"
    }

    fun score(transcript: String): OfflineScoreResult {
        val cleaned = stripSafetyPhrases(transcript)

        val matched = linkedMapOf<Category, String>()
        for (rule in rules) {
            if (rule.category in matched) continue
            val hit = rule.pattern.find(cleaned) ?: continue
            matched[rule.category] = hit.value.trim()
        }

        if (matched.isEmpty()) {
            return OfflineScoreResult(0, "", emptyList(), "", "LOW", emptySet())
        }

        val cats = matched.keys
        val score = scoreCategories(cats)
        val tactic = tacticFor(cats)
        val urgency = urgencyFor(score)
        // User-facing chips: the sign itself ("Asks for OTP / PIN / CVV"); the matched words stay in logs.
        val reasons = matched.keys.map { it.label }

        return OfflineScoreResult(
            score = score,
            tactic = tactic,
            reasons = reasons,
            explanation = explanationFor(cats),
            urgency = urgency,
            matchedCategories = cats.toSet()
        )
    }

    fun tacticFor(cats: Set<Category>): String = when {
        Category.AUTHORITY in cats && Category.ARREST_THREAT in cats -> "Fake Police / Illegal Parcel Scam"
        Category.REMOTE_ACCESS in cats -> "Remote Access App Scam"
        Category.COURIER in cats && (Category.OTP_REQUEST in cats || Category.PAYMENT in cats) -> "Courier Fee & OTP Harvesting"
        Category.BANK_KYC in cats -> "Authority Impersonation (Bank KYC)"
        Category.PRIZE in cats -> "Lottery / Refund Bait"
        Category.OTP_REQUEST in cats -> "OTP Harvesting"
        Category.ARREST_THREAT in cats || Category.AUTHORITY in cats -> "Authority Impersonation"
        Category.PAYMENT in cats -> "Financial Fraud"
        else -> "Suspicious Call"
    }

    fun explanationFor(cats: Set<Category>): String = when {
        Category.AUTHORITY in cats && Category.ARREST_THREAT in cats ->
            "Caller claims to be from police or a government agency and threatens arrest. Real agencies never arrest anyone over a phone or video call or ask for money to close a case."
        Category.REMOTE_ACCESS in cats ->
            "Caller wants you to install a screen-sharing app. This gives them control of your phone and banking apps."
        Category.OTP_REQUEST in cats ->
            "Caller is asking for a one-time code or PIN. No bank, courier or government office ever needs your OTP. Sharing it lets them take money from your account."
        Category.BANK_KYC in cats ->
            "Caller threatens that your account or card will be blocked. Banks do not block accounts over the phone; KYC is done at the branch or in the official app."
        Category.PRIZE in cats ->
            "Caller promises a prize or refund. Anyone asking you to pay a fee to receive money is a fraudster."
        Category.PAYMENT in cats ->
            "Caller is pressuring you to transfer money. Verify independently before paying anyone who called you."
        else ->
            "Caller is using pressure tactics common in phone fraud. Do not share personal details."
    }
}
