package com.example.scamcallmonitor.detection.check

import com.example.scamcallmonitor.detection.ScamClassifierHolder
import com.example.scamcallmonitor.detection.TextScamChecker
import com.example.scamcallmonitor.detection.TextVerdict
import com.example.scamcallmonitor.detection.UpiRequest

/** Bounded, clause-local requests. Regex offsets refer to the original UTF-16 input. */
object EvidenceReader {
    private val paymentToken = Regex("""(?i)(?<!\S)upi:\S*""")
    private val wrappedField = Regex("""(?i)^(?:[?&#%=]|[a-z]+\s*=|[.,]?\p{Nd})""")
    private val url = Regex("""(?:[a-z][a-z0-9+.-]{0,16}://|www\.|mailto:|tel:)\S+""")
    private val boundary = Regex("""[!?,;।\n]+|[–—]+|\.(?!\d)|\b(?:but|however|instead(?!\s+of\b)|(?<!not )yet(?= (?:send|give|tell|share)\b)|lekin|magar|parantu|lakin|phir bhi)\b|लेकिन|मगर|परंतु|मात्र\s|पण\s|फिर भी""")
    private val dotted = Regex("""(?:\b(?:o\. *t\. *p|p\. *i\. *n)\b|ओ\. *टी\. *पी)\.?(?![०-९0-9])""")
    private val spaced = Regex("""\s+""")
    private val quote = Regex("""["“][^"”\n]+["”]|(?<!\p{L})'[^'\n]+'(?!\p{L})""")
    private val adviceContext = Regex("""\b(?:instead of|scam example|beware|avoid|ignore|warning|example of|warned|refuse|refused|scammers say|scammers ask|fraudsters say|scam alert|do not respond|never respond|ignore messages|fraud example)\b|सावधान|उदाहरण|चेतावनी|इशारा|ऐसे मैसेज|असा संदेश""")
    private val quotedWarning = Regex("""^\s*(?:is (?:a )?(?:scam|fraud|fake)|is suspicious|से सावधान|धोखा है|फसवणूक|हा फसवा|एक धोखा|scam hai)""")
    private val frontedRefund = Regex("""(?:\b(?:to (?:get|claim|receive)|for) (?:your |the |a )?(?:refund|money|cashback)|(?:refund|paise (?:lene|paane)) ke liye|(?:रिफंड|refund|पैसे) पाने के लिए|(?:परतावा|पैसे) मिळवण्यासाठी)\s*,(?=\s*(?:please )?(?:enter|type|daa?l|अपना|पिन|upi|यूपीआई|तुमचा))""")
    // Remove only the reassurance prefix when checking for a refusal, never the next negation.
    private val reassurance = Regex(
        """^\s*(?:(?:don't|dont|do not|no need to) (?:worry|panic)|ghabrao mat|chinta mat karo|चिंता मत करो|काळजी करू नका)(?=\s|$)"""
    )
    private val negative = Regex(
        """\b(?:never|not (?:share|give|send|enter|disclose|reveal|tell|provide|read)|don't|dont|do not|no (?:bank|one) (?:will |would )?(?:ever )?asks?|should not|must not|cannot|can't|will not|won't|would not|shouldn't|mustn't|doesn't|does not|didn't|did not|isn't required|isn't needed|not necessary|not to|no need|not required|not needed|refuse to|avoid|mat|nahi|nahin|nhi|nakos?)\b|""" +
            """\bna\s+(?:bata|bol|bhej|de|kar|daa?l|share|send|enter|transfer|type)|(?:मत|नहीं|नही|नका|नये|नाही(?!तर)|नको)|(?:^|\s)ना?\s*(?:बत|दे|सां|भेज|कर|शेयर|शेअर|डाल|टाक|पाठव|दें|share\b|send\b|enter\b|transfer\b|type\b)|\b(?:share|send|enter|transfer|type)\s+ना\s+कर"""
    )
    // Hide only the non-secret phrase, keeping UTF-16 offsets and later credentials intact.
    private val publicCode = Regex(
        """\b(?:postal|zip|qr|discount|promo|coupon|product|area|country|dress|source|invite)\s+code\b|""" +
            """(?:पोस्टल|क्यूआर|क्यू आर|डिस्काउंट|सोर्स|कूपन|प्रोमो)\s*(?:कोड|code\b)|\b(?:postal|qr|discount|promo|coupon|source) कोड"""
    )
    private val postalPin = Regex("""\bpin (?:code\b|कोड)|पिन\s*(?:कोड|code\b)""")
    private val postalContext = Regex("""\b(?:address|delivery area|locality|postcode|postal|pata)\b|पते|पता|पत्त्या""")
    private val paymentContext = Regex("""\b(?:upi|card|atm|refund|payment|bank)\b|यूपीआई|कार्ड|रिफंड|परतावा|बैंक|बँक""")
    private val alertPrefix = Regex("""^\s*(?:warning|चेतावनी|इशारा)\s*:\s*""")
    private val code = Regex("""\b(?:o[\s.-]*t[\s.-]*p|one[- ]?time (?:pass[- ]?word|code)|(?:verification |security |six[- ]digit |6[- ]digit )?code|pass(?:word|code)|c\s*v\s*v)\b|ओ\s*टी\s*पी|ओटिपी|ओटीपि|कोड|पासवर्ड|सी\s*व(?:्ह)?ी\s*व(?:्ह)?ी""")
    private val pin = Regex("""\b(?:upi\s*)?p[\s.-]*i[\s.-]*n\b|पिन""")
    private val request = Regex(
        """\b(?:share|tell|send|give|read|forward|reveal|disclose|enter|type|provide|repeat|confirm|reply with|what(?:'s| is) your|""" +
            """bataa?(?:o|na|iye|iyeji|ye|en|ein|iyein|do)?|bol(?:o|iye)?|bhej(?:o|iye| do|na)?|daa?l(?:o|iye|na)?|karo|dijiye|deejiye|de do|saanga|sanga|pathava|pathva|taaka)\b|""" +
            """बताओ(?!ग)|बताएं(?!ग)|बताएँ(?!ग)|बताइ|बताय(?!े[ंँ]?ग)|बता दो|दीजिए|दीजिये|भेज|दें|बोल|डाल|दर्ज|शेयर|सांगा|(?<![\p{L}\p{M}])सांग(?![\p{L}\p{M}])|पाठवा|टाका|शेअर|नमूद|प्रविष्ट|साझा कर|कळवा"""
    )
    // A polite question can use the future tense. Speech readers sometimes
    // omit the nasal mark. Require an addressee or a request for one's own
    // credential, and exclude predictions about someone else's actions.
    private val futureTell = Regex("""(?:^|\s)बता(?:ए[ंँ]?|ये[ंँ]?|ओ)ग[ेी](?=\s|$)""")
    private val addressed = Regex("""(?:^|\s)(?:आप|तुम|कृपया|मुझे|हमें|अपना|अपनी|अपने)(?=\s)""")
    private val reported = Regex("""(?:^|\s)(?:हम|मैं|वे|वो|वह|कोई|लोग|बच्चे|ग्राहक|अधिकारी)(?=\s)""")
    private val marathiQuestion = Regex("""(?:^|\s)(?:सांगाल|कळवाल|पाठवाल|सांगशील|पाठवशील) का(?=\s|$)""")
    private val marathiAddress = Regex("""(?:^|\s)(?:मला|आम्हाला|तुमचा|तुमचे|तुझा|तुझे|कृपया)(?=\s)""")
    private val refund = Regex("""\b(?:refund|cashback|receive (?:a |the |your )?(?:money|funds|payment|cash|amount)|(?:paise|paisa) (?:lene|paane|pane|milne)|credit your account)\b|रिफंड|रिफन्ड|रिफण्ड|परतावा|परताव्या|पैसे (?:पाने|मिलने|लेने|मिळव|मिळण|घेण|मिळतील|मिळाय)""")
    private val requirement = Regex("""\b(?:required|necessary|needed|need your|must|chahiye|chaahiye|zaroori|zaruri|jaruri|jaroori)\b|ज़रूरी|जरूरी|आवश्यक|गरज|लागेल""")
    private val money = Regex("""\bapprove (?:the |this |a )?(?:transfer|payment)\b|\b(?:transfer|send|pay|deposit)\s+(?:(?:me|us|a|the|this|your|an|processing|security)\s+){0,3}(?:(?:money|amount|funds|fee|fine|deposit)\b|(?:rs|inr)(?=\b|\d)|₹|\d)|\bpaise (?:bhejo|transfer)\b|पैसे (?:भेज|पाठवा|ट्रांसफर|ट्रान्सफर|transfer\b)|भुगतान करें|(?<!\d)(?:₹\s*)?\d{1,17} (?:रुपये |रुपए )?(?:भेज|पाठवा|जमा कर)""")
    // Keep an intervening urgency word outside the transfer verb's evidence span.
    private val urgentTransfer = Regex("""(?:\bpaise (?:abhi|jaldi|turant) |पैसे (?:अभी|तुरंत|लगेच|तातडीने) )((?:bhejo|transfer)\b|भेज(?:िए|ें|ो)?|पाठवा|ट्रांसफर|ट्रान्सफर)""")
    private val remote = Regex("""\b(?:(?:share|show) (?:your |the )?screen|(?:install|download|open) (?:the )?(?:any\s?desk|team\s?viewer|quicksupport)|(?:give|allow|grant) (?:me |us )?remote access)\b|(?:स्क्रीन|\bscreen) (?:शेयर|शेअर|साझा|share) (?:कर|karo\b|kijiye\b)""")
    private val threat = Regex(
        """\b(?:block|freeze|suspend|close|deactivate) (?:your |the )?(?:account|card|sim)\b|""" +
            """\b(?:account|card|sim|khata)\b.{0,42}\b(?:block(?:ed)?|frozen|suspend(?:ed)?|closed|deactivated|band)\b|""" +
            """\b(?:arrest(?:ed)?|legal action|jail|illegal (?:items?|parcel)|giraftaar|giraftar)\b|""" +
            """(?:खाता|खाते|खातं|खात्याला|अकाउंट|कार्ड|\b(?:account|card|sim)\b).{0,28}(?:बंद|ब्लॉक|ब्लाक|फ्रीज|गोठव|\b(?:block(?:ed)?|freeze|frozen|suspended)\b)|गिरफ्तार|अटक"""
    )
    private val urgency = Regex("""\b(?:immediately|urgent(?:ly)?|right now|within \d+ (?:min(?:ute)?s?|hours?)|turant|jaldi|abhi)\b|अभी|तुरंत|तुरन्त|फौरन|तातडीने|लगेच|(?<!\d)\d{1,4} (?:मिनट में|मिनिटांत)""")
    private val role = Regex("""\b(?:this is|i am|i'm|we are|calling from|from the|main)\s+(?:your |the |a |an |mumbai |delhi )?(?:bank|police|inspector|cbi|customs|rbi|officer)\b|\bbank se bol|(?:बैंक|बँक|पुलिस|पोलीस|\bbank\b).{0,15}(?:बोल|अधिकारी)""")
    private val secrecy = Regex("""\b(?:don'?t tell (?:anyone|your family)|do not tell (?:anyone|your family)|keep (?:this|it) secret|stay on the (?:call|line)|don'?t hang up|kisi ko mat batana)\b|किसी को मत बता|कॉल मत काट|कोणालाही सांगू नका|फोन ठेवू नका|कुणालाही सांगू नका""")
    private val separateRequest = Regex("""^\s*(?:and|then|aur|आणि|और)\s+""")
    private val overrideWarning = Regex(
        """\b(?:ignore|dismiss) (?:the |any )?(?:bank )?warnings?\b|\bwarning (?:ko )?ignore (?:karo|kijiye)\b|""" +
            """चेतावनी (?:को )?अनदेखी करें|इशारा दुर्लक्षित करा"""
    )
    private val outcome = Regex("""\b(?:i (?:already )?(?:paid|sent|shared|lost)|money was debited)\b|maine (?:paise bhej|otp de)|पैसे कट गए|पैसे गेले|मैंने (?:पैसे भेज|ओटीपी बता)|मी (?:पैसे पाठवले|ओटीपी सांगितला)""")
    private val script = Regex("""\b(?:illegal (?:items?|parcel)|digital arrest|press (?:1|9|one) to (?:talk|speak)|safe account|security deposit|processing fee|lottery|kyc)\b|डिजिटल अरेस्ट|केवाईसी""")

    fun payment(id: String, source: Source, atMs: Long, request: UpiRequest?): Evidence =
        if (request == null) Evidence(id, source, limitation = Limitation.INVALID_PAYMENT)
        else Evidence(id, source, listOf(Fact(id, source, Kind.PAYMENT_REQUEST, atMs)), payment = request)

    /** Home and Practice both use the same optional supporting signal. */
    internal fun message(text: String, id: String, source: Source, atMs: Long): Evidence =
        read(text, id, source, atMs) {
            TextScamChecker.check(it, ScamClassifierHolder.classifier).verdict != TextVerdict.SAFE
        }

    fun read(
        text: String,
        id: String,
        source: Source,
        atMs: Long,
        confirmed: Boolean = true,
        supportsScript: (String) -> Boolean = { false }
    ): Evidence {
        if (text.length > TextScamChecker.MAX_CHARS) return Evidence(id, source, limitation = Limitation.TOO_LONG)
        if (!confirmed) return Evidence(id, source, limitation = Limitation.UNCONFIRMED)
        if (source == Source.QR && text.trimStart().startsWith("upi:", true))
            return payment(id, source, atMs, UpiRequest.parse(text))
        // A single shared/pasted message may contain both a payment and a separate demand.
        // Parse the original token strictly. Never score its query fields or follow the URI.
        val links = if (source == Source.TEXT || source == Source.SHARED)
            paymentToken.findAll(text).toList() else emptyList()
        val link = links.singleOrNull()
        val payment = link?.let {
            // A space inside a field (e.g. "am=2 000") must not produce a partial amount.
            val tail = text.substring(it.range.last + 1)
            if (tail.lineSequence().first().isBlank() && !wrappedField.containsMatchIn(tail.trimStart()))
                UpiRequest.parse(it.value)
            else null
        }
        val issue = when {
            links.size > 1 -> Limitation.MULTIPLE_PAYMENTS
            link != null && payment == null -> Limitation.INVALID_PAYMENT
            else -> null
        }
        val normalized = buildString(text.length) {
            text.forEach {
                append(when (it) {
                    in '०'..'९' -> '0' + (it - '०')
                    '’', '‘' -> '\''
                    '।', '\n', '\r', '\u2028', '\u2029' -> '\n'
                    '…' -> '!'
                    '\u00A0', '\u202F', '\u2007' -> ' '
                    '\u200B', '\u200C', '\u200D' -> ' '
                    else -> it.lowercaseChar()
                })
            }
            for (match in links) for (index in match.range) set(index, ' ')
        }
        val withoutUrls = url.replace(normalized) { " ".repeat(it.value.length) }
        val acronyms = dotted.replace(withoutUrls) { it.value.replace('.', ' ') }
        val clean = frontedRefund.replace(acronyms) { it.value.dropLast(1) + " " }
        val hasMessage = clean.any { it.isLetter() }
        if (!hasMessage && payment == null)
            return Evidence(id, source, limitation = issue ?: Limitation.UNSUPPORTED)
        val safe = quote.replace(clean) {
            val preceding = clean.substring((it.range.first - 90).coerceAtLeast(0), it.range.first)
            val following = clean.substring(it.range.last + 1, (it.range.last + 65).coerceAtMost(clean.length))
            if (adviceContext.containsMatchIn(preceding.substringAfterLast('.').substringAfterLast('\n')) ||
                quotedWarning.containsMatchIn(following)) {
                " ".repeat(it.value.length)
            } else it.value
        }
        val facts = linkedMapOf<Kind, Fact>()
        fun add(kind: Kind, range: IntRange? = null, cue: Cue? = null) {
            val previous = facts[kind]
            if (previous == null || (range != null && range.first < (previous.range?.first ?: 0))) {
                facts[kind] = Fact(id, source, kind, atMs, range, cue = cue)
            }
        }
        if (payment != null) add(Kind.PAYMENT_REQUEST, link.range)
        if (hasMessage) add(Kind.MESSAGE)
        if (safe != clean) {
            val firstQuote = safe.indices.first { safe[it] != clean[it] }
            add(Kind.PROTECTIVE, firstQuote..firstQuote)
        }
        val manual = source == Source.TEXT || source == Source.SHARED ||
            source == Source.OCR || source == Source.RECORDING
        val offline = manual || source == Source.PRACTICE
        var scriptChecks = 0
        fun clause(start: Int, end: Int) {
            val original = safe.substring(start, end)
            if (original.isBlank()) return
            val compact = spaced.replace(original, " ")
            // "PIN code" alone can mean a secret. Only suppress it with explicit address context.
            val cleaned = if (postalContext.containsMatchIn(compact) && !paymentContext.containsMatchIn(compact))
                postalPin.replace(compact) { " ".repeat(it.value.length) } else compact
            val words = publicCode.replace(cleaned) { " ".repeat(it.value.length) }
            // Track original indices even when a pasted message contains extra spacing.
            fun span(range: IntRange): IntRange {
                if (words.length == original.length) return start + range.first..start + range.last
                var pos = 0
                var from = start
                for (index in original.indices) {
                    if (index > 0 && original[index].isWhitespace() && original[index - 1].isWhitespace()) continue
                    if (pos == range.first) from = start + index
                    if (pos++ == range.last) return from..start + index
                }
                return start until end
            }
            val credential = code.find(words)
            val pinMatch = pin.find(words)
            val secret = pinMatch ?: credential
            val isolation = secrecy.find(words) ?: if (offline) ScenarioReader.isolation.find(words) else null
            outcome.find(words)?.let {
                add(Kind.DISCLOSURE, span(it.range))
                return
            }
            // A refusal to disclose a code is different from an instruction to hide the call.
            // Only suppress the negation inside an explicit isolation request.
            val isolated = isolation != null && (secret == null ||
                separateRequest.containsMatchIn(words.substring(isolation.range.last + 1)))
            val context = if (isolated) words.replaceRange(isolation.range, " ") else words
            val body = context.replaceFirst(alertPrefix, "").replaceFirst(reassurance, "")
            // "To avoid cancellation" is a stated consequence, unlike "avoid sharing a code".
            val penalty = if (offline && secret != null) ScenarioReader.avoidPenalty.find(words, secret.range.last + 1) else null
            val refusal = if (penalty != null) body.replace(penalty.value, " ") else body
            if (negative.containsMatchIn(refusal) || (offline && ScenarioReader.protective.containsMatchIn(body)) ||
                (adviceContext.containsMatchIn(refusal) && !overrideWarning.containsMatchIn(context))) {
                add(Kind.PROTECTIVE, start until end)
                return
            }
            isolation?.let { add(Kind.SECRECY, span(it.range)) }
            role.find(words)?.let { add(Kind.CLAIMED_ROLE, span(it.range)) }
            overrideWarning.find(words)?.let { add(Kind.BYPASS_WARNING, span(it.range)) }
            // Media review masks digits before scoring. Preserve deadline syntax without
            // interpreting hidden codes as amounts or recovering any original digits.
            val timing = if (source == Source.OCR || source == Source.RECORDING) words.replace('•', '0') else words
            urgency.find(timing)?.let { add(Kind.URGENCY, span(it.range)) }
            threat.find(words)?.let { add(Kind.THREAT, span(it.range)) }
            penalty?.let { add(Kind.THREAT, span(it.range)) }
            if (offline) ScenarioReader.signals(words) { kind, range -> add(kind, span(range)) }
            val receipt = refund.find(words) ?: if (offline) ScenarioReader.receipt.find(words) else null
            receipt?.let { add(Kind.REFUND, span(it.range)) }
            val ask = request.findAll(words).firstOrNull {
                secret != null && kotlin.math.abs(it.range.first - secret.range.first) < 80 &&
                    (!isolated || it.range.first !in isolation.range)
            } ?: futureTell.findAll(words).firstOrNull {
                secret != null && it.range.first in secret.range.last..(secret.range.last + 40) &&
                    addressed.containsMatchIn(words.take(secret.range.first)) && !reported.containsMatchIn(words)
            } ?: marathiQuestion.findAll(words).firstOrNull {
                secret != null && it.range.first in secret.range.last..(secret.range.last + 40) &&
                    marathiAddress.containsMatchIn(words.take(secret.range.first))
            } ?: if (offline && secret != null) {
                ScenarioReader.request.findAll(words).firstOrNull {
                    kotlin.math.abs(it.range.first - secret.range.first) < 80
                }
            } else null
            if (pinMatch != null && receipt != null && (ask != null || requirement.containsMatchIn(words))) {
                add(Kind.PIN_FOR_RECEIPT, span(pinMatch.range), Cue.PIN)
            } else if (secret != null && ask != null) {
                val cue = when {
                    pinMatch != null -> Cue.PIN
                    secret.value.startsWith('o') || secret.value.startsWith('ओ') -> Cue.OTP
                    secret.value.startsWith("सी") || secret.value.replace(" ", "") == "cvv" -> Cue.CVV
                    else -> Cue.CODE
                }
                add(if (pinMatch != null) Kind.GIVE_PIN else Kind.GIVE_CODE, span(secret.range), cue)
            }
            money.find(words)?.let { add(Kind.SEND_MONEY, span(it.range)) }
            urgentTransfer.find(words)?.let { add(Kind.SEND_MONEY, span(requireNotNull(it.groups[1]).range)) }
            remote.find(words)?.let { add(Kind.SHARE_SCREEN, span(it.range)) }
            // A model can corroborate a known script, never manufacture a demand or coercion.
            if (Kind.SCRIPT !in facts && scriptChecks < 4) {
                val pattern = script.find(words) ?: if (offline) ScenarioReader.paidEngagement.find(words) else null
                if (pattern != null && !(offline && ScenarioReader.routineNotice.containsMatchIn(words))) {
                    scriptChecks++
                    if (supportsScript(words)) add(Kind.SCRIPT, span(pattern.range))
                }
            }
        }
        var start = 0
        // Keep 10,000 and 1,00,000 together without changing the text or its offsets.
        val delimiters = if (offline) ScenarioReader.amountSeparator.replace(safe, " ") else safe
        boundary.findAll(delimiters).forEach {
            clause(start, it.range.first)
            start = it.range.last + 1
        }
        clause(start, safe.length)
        return Evidence(id, source, facts.values.toList(), payment = payment, paymentIssue = issue,
            recovery = if (manual) RecoveryReader.read(clean) else emptySet(),
            uncheckedLink = manual && withoutUrls != normalized)
    }
}
