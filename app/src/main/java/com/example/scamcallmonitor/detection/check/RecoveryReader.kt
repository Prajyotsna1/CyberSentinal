package com.example.scamcallmonitor.detection.check

/** Transient suggestions for the manual Help checklist. Never a verdict or call instruction. */
enum class Exposure { MONEY, SCREEN, SECRET }

internal object RecoveryReader {
    // Match direct statements only. In particular, a pasted example or a forwarded
    // conversation may describe someone else. A match still requires a user tap.
    private val reported = Regex(
        """["“”‘’«»]|(?:^|\s)['>]|\b(?:forwarded|fwd|quote|example|said|says|reported|wrote|bola|kaha|udaaharan)\b""" +
            """|फॉरवर्ड|फ़ॉरवर्ड|उदाहरण|कहा|बोला|म्हणाल|असे सांगितले"""
    )
    private val split = Regex("""[.!?।,;\n]+|\s+(?:but|and|और|आणि|aur|lekin|लेकिन|पण)\s+""")
    private val denial = Regex(
        """\b(?:no|not|never|didn't|didnt|haven't|hadn't|if|nahi+n?|nhi|mat|agar)\b|नहीं|नही|नाही|मत |नका|अगर|यदि|जर """
    )
    private const val ME = """(?:i(?: have|'ve)? (?:just |already )?)"""
    private const val CODE = """(?:(?:upi |यूपीआई )?(?:otp|o t p|pin(?! code\b)|cvv|password|passcode|verification code|security code|ओटीपी|ओ टी पी|पिन|पासवर्ड|सीवीवी))"""
    private const val LOCAL = """(?:maine|mene|मैंने|मैने|मी) (?:apna |mera |अपना |मेरा |माझा |माझे )?"""
    private const val SENT = """(?:de diya|diya|bata diya|bhej diya|share kiya|share kar diya|bata di|bhej di|बता दिया|बताया|भेज दिया|दे दिया|दिया|शेयर किया|साझा किया|सांगितला|दिला|पाठवला|शेअर केला|शेअर केली)"""
    private val credential = Regex(
        """^(?:${ME}(?:shared|sent|gave|entered|revealed|disclosed|told|provided) (?:(?:them|him|her|someone) )?(?:my |the |a |an )?$CODE|$LOCAL$CODE $SENT)(?:\s|$)"""
    )
    private val money = Regex(
        """^(?:${ME}(?:paid(?! (?:attention|tribute|respects|a visit)\b)(?:\s|$)|(?:lost|sent|transferred) (?:the |my |some )?(?:money\b|funds\b|cash\b|₹|rs\b|inr\b|\d+\s*(?:rupees|rs)\b))""" +
            """|(?:my |the )?(?:money|funds|(?:bank )?account|amount) (?:was |got |has been |is )?debited\b""" +
            """|(?:mere |मेरे |माझे )?(?:paise (?:kat|cut) gaye|पैसे कट गए|पैसे कट गये|पैसे गेले|पैसे कापले गेले)""" +
            """|$LOCAL(?:paise (?:bhej diye|bheje|de diye|transfer kiye)|payment (?:kiya|kar di)|पैसे (?:भेज दिए|भेजे|दिए|पाठवले|दिले|गमावले)|भुगतान किया))"""
    )
    private val screen = Regex(
        """^(?:${ME}(?:shared my screen|gave (?:them )?remote access|allowed screen sharing)|""" +
            """$LOCAL(?:screen|स्क्रीन) (?:share ki|share kar di|शेयर की|साझा की|शेअर केली))(?:\s|$)"""
    )
    fun read(normalized: String): Set<Exposure> {
        if (reported.containsMatchIn(normalized)) return emptySet()
        return buildSet {
            for (part in split.split(normalized)) {
                val clause = part.trim().replace(spaces, " ")
                if (clause.isEmpty() || denial.containsMatchIn(clause)) continue
                if (credential.containsMatchIn(clause)) add(Exposure.SECRET)
                if (money.containsMatchIn(clause)) add(Exposure.MONEY)
                if (screen.containsMatchIn(clause)) add(Exposure.SCREEN)
            }
        }
    }
    private val spaces = Regex("""\s+""")
}
