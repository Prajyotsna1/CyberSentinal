package com.example.scamcallmonitor.detection.check

/**
 * Extra signals for the offline checker. Called after link, public-code, advice and
 * disclosure filtering. The same rules run on Practice, never on live call audio.
 * Match the offer separately from the action so either can be removed at review.
 */
internal object ScenarioReader {
    private fun alternatives(vararg patterns: String) = Regex(patterns.joinToString("|"))

    private val returns = alternatives(
        """\b(?:daily|weekly|monthly) [0-9•]{1,3} ?(?:%|percent) (?:kamaiye|kamao|profit|returns?)\b""",
        """(?:रोज़?|दररोज) [0-9•]{1,3} ?(?:%|प्रतिशत|टक्के) (?:कमाएँ|कमाएं|कमवा|नफा)""",
        """\b(?:(?:guaranteed?|assured|risk[- ]free) (?:[0-9•]{1,3} ?(?:%|percent) )?(?:daily |weekly |monthly |trading )?(?:returns?|profits?|gains?|munafa)|double your (?:money|investment)|(?:money|paisa|paise) (?:double|dugna|doguna)|pakka (?:profit|munafa)|(?:profit|return|munafe) ki guarantee)\b""",
        """(?:पक्का|तय|गारंटीड|बिना जोखिम के) (?:मुनाफ़?ा|फायदा|रिटर्न)|(?:मुनाफ़?े|रिटर्न) की गारंटी|पैस[ेा] (?:दोगुन[ाे]|दुप्पट)""",
        """(?:हमखास|खात्रीशीर|जोखीम न घेता) (?:नफा|परतावा)|नफ्याची हमी"""
    )
    private val investment = alternatives(
        """\b(?:we have|join) (?:our |a )?(?:stock tips?|stock advisory|crypto trading) group\b""",
        """\b(?:join|enter) (?:our |the |this )?(?:vip |private )?(?:investment|trading|stock tips?) group\b""",
        """\b(?:trading|investment) group (?:mein |me )?join\b|(?:ट्रेडिंग|निवेश|गुंतवणूक) (?:ग्रुप|समूह|गट)(?: में|मध्ये)? (?:जुड़|शामिल|सामील|जॉइन)""",
        """\b(?:your (?:trading|investment) (?:balance|profits?|gains?) (?:has |have |is |are )?(?:doubled|ready|up)|your (?:first|trial) (?:payout|profit) (?:was |is )?(?:sent|credited|paid))\b"""
    )
    private val withdrawal = alternatives(
        """\b(?:profit|paise|earnings) withdraw karne (?:se pehle|ke liye)\b|\b(?:pay to withdraw|before withdrawal)\b""",
        """\b(?:withdrawal|payout|profits?|earnings) (?:is |has been )?(?:on hold|locked|blocked|frozen|stuck|pending|block|atka|ruka)\b""",
        """\b(?:unlock|release|unfreeze|withdraw|claim) (?:the |your )?(?:trading |investment )?(?:profits?|gains?|payout|withdrawal|earnings|winnings|commission|funds)\b""",
        """\b(?:profit|earnings|paise|paisa|kamai) nika+lne ke liye\b|\bwithdrawal (?:unlock|release|chalu)\b""",
        """(?:निकासी|भुगतान|रकम|पैसे|मुनाफ़?ा) (?:रुक|अटक|ब्लॉक|चालू)|(?:मुनाफ़?ा|कमाई|पैसे|रकम) निकालने के लिए""",
        """(?:रक्कम|पैसे|पेमेंट) (?:अडकल|थांबल)|(?:नफा|कमाई|पैसे|रक्कम) काढण्यासाठी"""
    )
    private val task = alternatives(
        """\btask complete karne ke liye\b|\bprepaid tasks?\b""",
        """\brupees per (?:like|rating|review)\b""",
        """\b(?:paid tasks?|task (?:commission|earnings|bonus)|(?:unlock (?:the )?next task|agla task unlock)|like videos? for (?:money|cash)|earn (?:money )?(?:rating|reviewing)|videos? like karke (?:paise )?kamao|hotel rating se kamao)\b""",
        """पेड टास्क|टास्क(?: का |चे )(?:कमीशन|कमिशन)|अगला टास्क खोल|पुढचा टास्क सुरू|लाइक (?:करके|करून) पैसे कम|रेटिंग (?:देकर|देऊन) कम"""
    )
    private val prize = alternatives(
        """\b(?:you (?:have )?won (?:a |the |our )?(?:lucky draw|(?:kbc )?lottery|prize)|(?:release|unlock) (?:the |your )?prize)\b""",
        """\b(?:lucky draw|lottery) (?:mein |me )?.{0,36}\b(?:jeete|jeeta|jeet gaye)\b""",
        """(?:आपने|आपने एक) (?:लॉटरी|इनाम) जीत|तुम्ही (?:लॉटरी|बक्षीस) जिंकल|(?:इनाम पाने|बक्षीस मिळवण्या)(?: के लिए|साठी)"""
    )
    private val upfront = alternatives(
        """\bpre[- ]approved loan\b""",
        """\b(?:get|secure|confirm|reserve) (?:a |the |your )?(?:job(?: offer)?|loan)\b|\b(?:loan (?:is |has been )?(?:approved?|sanction(?:ed)?)|before disbursal)\b""",
        """\b(?:(?:job|naukri) (?:paane|pakki karne)|loan lene) ke liye\b""",
        """(?:नौकरी|नोकरी|लोन|कर्ज) (?:पाने|पक्की|मंजू?र|मंज़ूर|मिळवण्यासाठी)"""
    )
    private val safeAccount = alternatives(
        """\b(?:safe|secure|surakshit) (?:account|kha+te)\b""",
        """सुरक्षित खात(?:े|्यात|्याला)|सेफ अकाउंट"""
    )

    // Amounts include the bullets from already masked, user-reviewed media.
    private val transfer = alternatives(
        """\b(?:pay (?:the )?gst|pay (?:the )?registration charges|transfer (?:your |the )?account balance|invest today)\b""",
        """\b(?:send|deposit|invest|pay) (?:one|two|three|four|five|ten|twenty|fifty) (?:hundred|thousand|lakh) rupees\b""",
        """\b(?:open (?:it|the link) and pay (?:through|via|by) upi|pay (?:the |a )?redelivery (?:charge|fee))\b""",
        """\b(?:processing fee|fees?|tax|payment) (?:[0-9•][0-9•,]{0,14} )?(?:jama |pay |transfer )?karni hogi\b""",
        """\bpehle [0-9•][0-9•,]{0,14} (?:rupaye |rupees )?(?:dalo|daalo|jama karo)\b""",
        """\binvest (?:now|in (?:our|this|the) (?:app|trading platform|scheme|fund))\b|\b(?:recharge|top up) (?:with )?(?:₹|[0-9•])""",
        """\b(?:recharge|jama|deposit|transfer|pay) karna (?:hoga|padega)\b|\b(?:fees?|paise) bhejiye\b""",
        """\b(?:pay|paying|transfer|send|deposit|move|invest) (?:(?:the|an?|your|more|joining|advance|processing|insurance|registration|verification|delivery|security|extra|remaining|refundable|membership|withdrawal|unlock) ){0,4}(?:(?:fees?|tax|deposit|charge|money|savings|funds|capital|amount|cash)\b|₹|[0-9•])""",
        """\b(?:recharge|top up) (?:the |your )?wallet\b""",
        """\b(?:fees?|tax|fine|charge|deposits?|paise|amount|payment|wallet|\d{1,9} (?:rupaye|rupees)) (?:(?:abhi|jaldi|turant) )?(?:pay |transfer |jama |recharge )?(?:karo|kijiye|kar do|bharo|do|bhej(?:iye|o| do)|chukao)\b""",
        """\b(?:invest|deposit|recharge) (?:karo|kijiye|kar do)\b""",
        """(?<![\p{L}\p{M}])(?:फीस?|फ़ीस|शुल्क|कर(?= भरा)|टैक्स|जुर्माना|दंड|डिपॉजिट|डिपॉझिट|पेमेंट|चार्ज|रकम|रक्कम|पैसे|वॉलेट|₹[0-9•]{1,9}) (?:अभी |तुरंत |लगेच |तातडीने )?(?:(?:जमा|रिचार्ज|ट्रांसफर|ट्रान्सफर) )?(?:करें|कीजिए|करो|करा|भरा|भरें|भर दें|दें|द्या|चुकाएँ|भेजें|भेजिए|पाठवा|वळवा|डालें|लगाएँ|गुंतवा)(?![\p{L}\p{M}])""",
        """(?:गुंतवणूक करा|निवेश करें)"""
    )

    // Only suppress the optional model corroboration on routine notices.
    // An actual demand, threat or private code request remains independently actionable.
    val routineNotice = alternatives(
        """\bprocessing fee\b.{0,32}\b(?:was |already )?(?:deducted|charged|paid)\b|\bstatement\b.{0,40}\bprocessing fee\b""",
        """\bkyc\b.{0,36}\b(?:visit (?:your |the )?branch|branch (?:jaao|jao|jaayein))\b|केवाईसी.{0,42}शाखा (?:जाएँ|जाएं)"""
    )
    private val interveningTime = Regex(""" (?:abhi|jaldi|turant|अभी|तुरंत|लगेच|तातडीने) """)
    private val remote = alternatives(
        """(?<![\p{L}\p{M}])(?:any ?desk|team ?viewer|quicksupport|एनीडेस्क|टीमव्यूअर) (?:install|download|इंस्टॉल|इन्स्टॉल|डाउनलोड) (?:करें|कीजिए|करा|karo|kijiye|kar lo)""",
        """(?:स्क्रीन|\bscreen) (?:दिखाएँ|दिखाएं|दिखाओ|दाखवा|dikhao|dikhaiye|share kijiye)"""
    )
    private val urgency = Regex("""\b(?:right away|act now|fatafat|only (?:five|ten|\d+) minutes? left)\b|फ़ौरन|तत्काल|आत्ताच|त्वरित|ताबडतोब|तात्काळ""")
    private val threat = alternatives(
        """\b(?:account|card|sim) will close\b|सिम (?:बंद|ब्लॉक)|(?:अवैध सामान|बेकायदेशीर वस्तू)""",
        """\b(?:shipment|parcel|package) (?:has been seized|customs mein pakda)\b|\bcase (?:is |has been )?registered (?:on|against) your\b"""
    )
    private val authority = Regex("""\b(?:cbi|customs) officer se baat\b|(?:कस्टम|सीमाशुल्क|आरबीआई|आरबीआय) अधिकारी""")
    val isolation = Regex("""\b(?:call mat (?:kaatna|kaat|katna)|stay on (?:the |this )?video call)\b""")
    val paidEngagement = Regex("""\b(?:like|rate) (?:instagram |youtube )?(?:posts?|videos?) (?:and (?:earn|you get)|to earn)\b""")
    val avoidPenalty = Regex("""\bto avoid (?:return|cancellation|suspension|a penalty)\b""")
    val amountSeparator = Regex("""(?<=[0-9•]),(?=[0-9•]{2,3}(?:[, ]|$|[.!?]))""")
    val request = Regex("""\bneeds? your (?=otp|pin|cvv|password|verification code)|पढ़कर सुनाएँ|वाचून दाखवा|\bpadh ke sunao\b|(?<![\p{L}\p{M}])द्या(?![\p{L}\p{M}])""")
    val receipt = Regex("""कैशबैक|कॅशबॅक""")
    val protective = alternatives(
        """\b(?:not guaranteed|no guaranteed|nobody can|warned against|beware of|no (?:upfront |advance )?(?:fee|deposit)|is a scam|is fraud|is fake|are fake|scam se|jhaanse|kabhi .{0,15}na do)\b""",
        """झाँसे|फसवणुकीचा|नसते|नसतो|गारंटी नहीं|(?:^| )न भरें"""
    )

    fun signals(words: String, add: (Kind, IntRange) -> Unit) {
        investment.find(words)?.let { add(Kind.INVESTMENT_OFFER, it.range) }
        returns.find(words)?.let { add(Kind.RETURN_PROMISE, it.range) }
        withdrawal.find(words)?.let { add(Kind.WITHDRAWAL, it.range) }
        (task.find(words) ?: paidEngagement.find(words))?.let { add(Kind.TASK_OFFER, it.range) }
        prize.find(words)?.let { add(Kind.PRIZE_OFFER, it.range) }
        upfront.find(words)?.let { add(Kind.JOB_OR_LOAN, it.range) }
        safeAccount.find(words)?.let { add(Kind.SAFE_ACCOUNT, it.range) }
        transfer.find(words)?.let { action ->
            // Only the action after the time word supports the demand, leaving two
            // disjoint spans when urgency falls between a fee and its payment verb.
            val time = interveningTime.find(action.value)
            val start = action.range.first + (time?.let { it.range.last + 1 } ?: 0)
            add(Kind.SEND_MONEY, start..action.range.last)
        }
        remote.find(words)?.let { add(Kind.SHARE_SCREEN, it.range) }
        urgency.find(words)?.let { add(Kind.URGENCY, it.range) }
        threat.find(words)?.let { add(Kind.THREAT, it.range) }
        authority.find(words)?.let { add(Kind.CLAIMED_ROLE, it.range) }
    }
}
