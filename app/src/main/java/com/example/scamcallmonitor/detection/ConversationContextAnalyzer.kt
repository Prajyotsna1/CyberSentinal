/*
 * CyberSentinel: conversation context analysis.
 *
 * Scammers rarely say everything in one sentence. A typical call is a story, then pressure, then a
 * demand, spread over minutes:
 *
 *   1. "This is Mumbai Police, a parcel in your name has drugs."      (story)
 *   2. "You must stay on the line, don't tell your family."           (pressure)
 *   3. "You will get a 6-digit message now."                          (sets up the code)
 *   4. "Read it out to me quickly."                                   (demand - harmless alone)
 *
 * Scored one sentence at a time, line 4 is 0. This analyzer reads the caller's whole call and:
 *   - remembers every warning sign from any earlier sentence (not just the last few);
 *   - resolves vague follow-ups ("read it to me", "send it", "open it") against what was mentioned
 *     earlier (a code, an amount, an app or link) and counts them as the real request;
 *   - recognises the scam script order (story -> pressure -> demand) and a caller who keeps asking.
 *
 * The result is a drop-in [OfflineScoreResult], so the live call and the "Is this a scam?" checker
 * use it exactly where they used the single-text keyword score. Pure Kotlin for JVM unit tests.
 */

package com.example.scamcallmonitor.detection

import com.example.scamcallmonitor.detection.OfflineScamScorer.Category

data class ConversationContext(
    /** Call-level verdict: every sign across the call plus context bonuses. */
    val result: OfflineScoreResult,
    val sentenceCount: Int,
    /** Vague follow-ups that only became requests because of something said earlier. */
    val linkedFollowUps: List<LinkedFollowUp>,
    /** Story, pressure and demand all appear, with the story before the demand. */
    val followsScamScript: Boolean,
    /** A story or pretext came first and a demand followed in a later sentence. */
    val buildsUpToDemand: Boolean,
    /** Number of different sentences that ask for a code, money, an app or ID documents. */
    val askCount: Int,
    /** Per-sentence suspicion (0..99) including resolved follow-ups, in call order. */
    val sentenceScores: List<Int>,
    /** Highest score any single sentence gets on its own, for comparison/logging. */
    val bestIsolatedScore: Int,
    /** Sentences where a warning sign appeared for the first time in the call, in call order. */
    val events: List<ContextEvent> = emptyList()
) {
    /** How much reading the call as a whole added over the best single sentence. */
    val contextLift: Int get() = (result.score - bestIsolatedScore).coerceAtLeast(0)
}

/** A sentence that brought new warning signs into the call. */
data class ContextEvent(
    val sentenceIndex: Int,
    /** Signs first seen in this sentence. */
    val categories: Set<Category>,
    /** True when a sign only counts because of something said earlier ("read it out to me"). */
    val linked: Boolean
)

data class LinkedFollowUp(
    val category: Category,
    /** Sentence that introduced the code / amount / app. */
    val topicSentence: Int,
    /** Sentence with the vague request ("read it to me"). */
    val followUpSentence: Int
)

object ConversationContextAnalyzer {

    /** A vague follow-up is linked only to a topic mentioned within this many sentences. */
    const val FOLLOW_UP_REACH = 15

    /** Sentences that count when the caller has not asked for anything yet. */
    const val RECENT_WINDOW = 12

    const val BUILD_UP_BONUS = 6
    const val SCRIPT_BONUS = 6
    const val INSISTING_BONUS = 5

    // Shown as warning-sign chips next to the category signs.
    const val SIGN_LINKED_CODE = "Asks for the code mentioned earlier"
    const val SIGN_LINKED_MONEY = "Asks to pay the amount mentioned earlier"
    const val SIGN_LINKED_APP = "Asks to open the app / link mentioned earlier"
    const val SIGN_SCRIPT = "Story, then pressure, then a demand"
    const val SIGN_BUILD_UP = "Story leads up to a demand"
    const val SIGN_INSISTING = "Keeps asking again and again"

    private enum class Topic(val askCategory: Category, val sign: String) {
        CODE(Category.OTP_REQUEST, SIGN_LINKED_CODE),
        MONEY(Category.PAYMENT, SIGN_LINKED_MONEY),
        APP(Category.REMOTE_ACCESS, SIGN_LINKED_APP),
    }

    private val PRETEXT = setOf(Category.AUTHORITY, Category.BANK_KYC, Category.COURIER, Category.PRIZE)
    private val PRESSURE = setOf(Category.ARREST_THREAT, Category.URGENCY, Category.SECRECY)
    private val ASK = setOf(Category.OTP_REQUEST, Category.REMOTE_ACCESS, Category.PAYMENT, Category.IDENTITY_DOCS)

    private fun en(vararg alternatives: String) =
        Regex("\\b(?:${alternatives.joinToString("|")})\\b", RegexOption.IGNORE_CASE)

    private fun deva(vararg alternatives: String) = Regex(alternatives.joinToString("|"))

    /** Something that a later "it / that" can refer to. */
    private val topicPatterns: Map<Topic, List<Regex>> = mapOf(
        Topic.CODE to listOf(
            // Not plain "message" / "text": friends send those all the time.
            en("otp", "codes?", "pin", "cvv", "digits?", "verification", "(?:4|6|four|six)[- ]digit", "sms code"),
            deva("ओटीपी", "कोड", "अंक"),
        ),
        Topic.MONEY to listOf(
            // Not "fine": "I'm fine" would open a money topic.
            en("rs\\.?", "rupees?", "rupaye", "amount", "payment", "penalty", "jurmana", "fees?", "charges?", "deposit", "upi",
                "paise?", "paisa", "money", "\\d+ ?(?:k|thousand|lakh|hazaar)"),
            deva("रुपये", "रुपए", "पैसे", "रक्कम", "राशि", "जुर्माना", "दंड"),
        ),
        Topic.APP to listOf(
            en("apps?", "application", "links?", "play ?store", "apk", "website", "url", "software"),
            deva("ऐप", "ॲप", "लिंक", "एप्लिकेशन"),
        ),
    )

    private const val OBJ = "(?: it| that| this| those| them| the (?:number|numbers|digits|code|amount|money|link|app))"

    /** Requests that mean nothing on their own ("read it to me") but are a demand after a topic. */
    private val followUpPatterns: Map<Topic, List<Regex>> = mapOf(
        Topic.CODE to listOf(
            en("(?:read|tell|share|send|give|say|forward|repeat|type)(?: me| us)?$OBJ(?: out| back| to me| here| now| quickly)?",
                "reply(?: back)?(?: with)?$OBJ",
                "(?:what|which) (?:number|numbers|digits|code) (?:did|have) you (?:get|got|receive|received)",
                "(?:what|which) (?:number|numbers|digits) (?:came|has come|is it|are they)",
                "(?:wo|woh|vo|voh)(?: number| code| digits?)? (?:bata|bol|bhej)\\w*",
                "(?:number|digits) (?:bata|bol)\\w*"),
            deva("वो बता", "वह बता", "वो नंबर", "नंबर बता", "नंबर बोल", "ते सांगा", "नंबर सांगा", "आकडे सांगा"),
        ),
        Topic.MONEY to listOf(
            en("(?:send|transfer|pay|deposit)$OBJ",
                "(?:do|make|complete) the (?:payment|transfer)",
                "(?:bhej|transfer kar|pay kar|jama kar)(?:o|do|iye|dijiye)"),
            deva("भेज दो", "भेज दीजिए", "भेजिए", "पाठवा", "ट्रांसफर करो", "ट्रांसफर करा", "जमा करो"),
        ),
        Topic.APP to listOf(
            en("(?:open|install|download|click|tap)(?: on)?$OBJ",
                "(?:allow|accept|give|grant) (?:the |all )?(?:permissions?|access)",
                "(?:khol|install kar|download kar)(?:o|do|iye|dijiye)"),
            deva("ओपन करो", "खोलो", "इंस्टॉल करो", "डाउनलोड करो", "लिंक पर क्लिक", "परमिशन दो", "उघडा"),
        ),
    )

    private class SentenceInfo(
        val cats: Set<Category>,
        val topics: Set<Topic>,
        val followUps: Set<Topic>,
        val isolatedScore: Int
    )

    private fun read(sentence: String): SentenceInfo {
        val own = OfflineScamScorer.score(sentence)
        val cleaned = OfflineScamScorer.stripSafetyPhrases(sentence)
        fun matches(map: Map<Topic, List<Regex>>) =
            map.filterValues { patterns -> patterns.any { it.containsMatchIn(cleaned) } }.keys
        return SentenceInfo(own.matchedCategories, matches(topicPatterns), matches(followUpPatterns), own.score)
    }

    /** @param sentences the caller's sentences in call order (the in-progress partial may be last). */
    fun analyze(sentences: List<String>): ConversationContext {
        val lines = sentences.map { it.trim() }.filter { it.isNotEmpty() }
        val infos = lines.map(::read)

        // Category -> first sentence index where it appears (directly or via a resolved follow-up).
        val firstSeen = linkedMapOf<Category, Int>()
        val askSentences = sortedSetOf<Int>()
        val links = mutableListOf<LinkedFollowUp>()
        val lastTopic = mutableMapOf<Topic, Int>()
        val sentenceCats = infos.map { it.cats.toMutableSet() }
        val events = mutableListOf<ContextEvent>()

        infos.forEachIndexed { i, info ->
            for (topic in info.followUps) {
                if (topic.askCategory in info.cats) continue // already an explicit request
                val from = lastTopic[topic] ?: continue
                if (i - from > FOLLOW_UP_REACH) continue
                links += LinkedFollowUp(topic.askCategory, from, i)
                sentenceCats[i] += topic.askCategory
            }
            // A sentence can both introduce a topic and refer to it ("send the code you got").
            for (topic in info.topics) lastTopic[topic] = i
            val fresh = sentenceCats[i].filter { it !in firstSeen }.toSet()
            if (fresh.isNotEmpty()) {
                val linked = links.any { it.followUpSentence == i && it.category in fresh }
                events += ContextEvent(i, fresh, linked)
            }
            for (cat in sentenceCats[i]) firstSeen.putIfAbsent(cat, i)
            if (sentenceCats[i].any { it in ASK }) askSentences += i
        }

        // Whole-call memory only once the caller asks for something. Without a demand, a long
        // harmless call (a delivery helpline: "refund" ... "parcel" ... "urgent") would slowly pile
        // up signs, so only the last RECENT_WINDOW sentences count, as before.
        val cats = if (askSentences.isNotEmpty()) firstSeen.keys.toSet()
        else sentenceCats.takeLast(RECENT_WINDOW).flatten().toSet()
        val pretextAt = firstSeen.filterKeys { it in PRETEXT }.values.minOrNull()
        val pressureAt = firstSeen.filterKeys { it in PRESSURE }.values.minOrNull()
        val askAt = askSentences.firstOrNull()

        val buildsUp = pretextAt != null && askAt != null && pretextAt < askAt
        val involved = listOfNotNull(pretextAt, pressureAt, askAt).toSet()
        val script = buildsUp && pressureAt != null && involved.size >= 2
        val insisting = askSentences.size >= 2

        var score = OfflineScamScorer.scoreCategories(cats)
        if (buildsUp) score += BUILD_UP_BONUS
        if (script) score += SCRIPT_BONUS
        if (insisting) score += INSISTING_BONUS
        score = score.coerceAtMost(99)

        val reasons = buildList {
            links.map { link -> Topic.entries.first { it.askCategory == link.category }.sign }.distinct().forEach(::add)
            cats.forEach { add(it.label) }
            when {
                script -> add(SIGN_SCRIPT)
                buildsUp -> add(SIGN_BUILD_UP)
            }
            if (insisting) add(SIGN_INSISTING)
        }.distinct()

        val explanation = if (cats.isEmpty()) "" else buildString {
            append(OfflineScamScorer.explanationFor(cats))
            if (script) append(" The call follows a typical scam script: a story first, then pressure, then a demand.")
            else if (links.isNotEmpty()) append(" The caller is pushing for something they brought up earlier in the call.")
        }

        val result = OfflineScoreResult(
            score = score,
            tactic = if (cats.isEmpty()) "" else OfflineScamScorer.tacticFor(cats),
            reasons = if (cats.isEmpty()) emptyList() else reasons,
            explanation = explanation,
            urgency = OfflineScamScorer.urgencyFor(score),
            matchedCategories = cats
        )
        return ConversationContext(
            result = result,
            sentenceCount = lines.size,
            linkedFollowUps = links,
            followsScamScript = script,
            buildsUpToDemand = buildsUp,
            askCount = askSentences.size,
            sentenceScores = sentenceCats.mapIndexed { i, c ->
                maxOf(infos[i].isolatedScore, OfflineScamScorer.scoreCategories(c))
            },
            bestIsolatedScore = infos.maxOfOrNull { it.isolatedScore } ?: 0,
            events = events
        )
    }

    /**
     * The most suspicious sentences of the whole call (in call order) as one short text for the
     * classifier. The model was trained on 1-3 sentence snippets, so instead of feeding it the whole
     * call it gets the strongest evidence from anywhere in the call, e.g. the "police" line from
     * minute 1 together with the "transfer the money" line from minute 6.
     */
    fun evidenceWindow(sentences: List<String>, context: ConversationContext, size: Int = 3): String {
        val lines = sentences.map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.size != context.sentenceScores.size) return ""
        return context.sentenceScores.withIndex()
            .filter { it.value > 0 }
            .sortedWith(compareByDescending<IndexedValue<Int>> { it.value }.thenByDescending { it.index })
            .take(size)
            .sortedBy { it.index }
            .joinToString(" ") { lines[it.index] }
    }

    /** Splits pasted text (an SMS thread, a WhatsApp chat, notes of a call) into sentences. */
    fun splitSentences(text: String): List<String> =
        text.split(Regex("(?<=[.!?।])\\s+|\\n+")).map { it.trim() }.filter { it.isNotEmpty() }
}
