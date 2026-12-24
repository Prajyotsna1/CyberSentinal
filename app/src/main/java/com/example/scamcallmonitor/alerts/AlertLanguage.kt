package com.example.scamcallmonitor.alerts

import java.util.Locale

enum class AlertLanguage(val code: String, val displayName: String, val locale: Locale) {
    HINDI("hi", "हिंदी", Locale.forLanguageTag("hi-IN")),
    MARATHI("mr", "मराठी", Locale.forLanguageTag("mr-IN")),
    HINGLISH("hi-Latn", "Hinglish", Locale.forLanguageTag("hi-Latn-IN")),
    ENGLISH("en", "English", Locale.forLanguageTag("en-IN"));

    companion object {
        fun fromCode(code: String?) = entries.firstOrNull { it.code == code } ?: HINDI
    }
}

enum class SpokenMessage(private val hi: String, private val mr: String, private val en: String) {
    OTP_DURING_CALL(
        hi = "सावधान! आपको अभी ओटीपी आया है। इस कॉल पर कोई यह कोड मांग सकता है। ओटीपी किसी को मत बताओ। फ़ोन काट दो।",
        mr = "सावधान! तुम्हाला आत्ताच ओटीपी आला आहे. या कॉलवर कोणी हा कोड मागू शकतो. ओटीपी कोणालाही सांगू नका. फोन कट करा.",
        en = "Warning! You just received an OTP. Someone on this call may ask for this code. Never share your OTP. Hang up."
    ),
    SCAM_CALL(
        hi = "सावधान! यह कॉल धोखाधड़ी हो सकती है। कोई ओटीपी, पिन या पैसे मत दो। फ़ोन काट दो।",
        mr = "सावधान! हा कॉल फसवणुकीचा असू शकतो. ओटीपी, पिन किंवा पैसे देऊ नका. फोन कट करा.",
        en = "Warning! This call may be a scam. Do not share any OTP, PIN or money. Hang up."
    );

    fun textFor(lang: AlertLanguage) = when (lang) {
        AlertLanguage.HINDI, AlertLanguage.HINGLISH -> hi
        AlertLanguage.MARATHI -> mr
        AlertLanguage.ENGLISH -> en
    }
}

/**
 * Recognises our own spoken warning when the call recording picks it up
 * (seen on a real test call: "This call may be a scam. Do not share any of-"), so it is not
 * shown as the caller's words or fed back into detection. Pure Kotlin for unit tests.
 */
object OwnWarningFilter {
    private val warningWordSets: List<Set<String>> by lazy {
        SpokenMessage.entries.flatMap { msg -> AlertLanguage.entries.map { tokenize(msg.textFor(it)).toSet() } }
    }

    fun matches(transcript: String): Boolean {
        val words = tokenize(transcript)
        if (words.size < 3) return false
        return warningWordSets.any { warning -> words.count { it in warning } >= words.size * 0.6 }
    }

    private fun tokenize(text: String): List<String> =
        text.lowercase().split(Regex("[^\\p{L}\\p{N}\\p{M}]+")).filter { it.isNotBlank() }
}
