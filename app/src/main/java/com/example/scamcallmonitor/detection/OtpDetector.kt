/*
 * CyberSentinel: OTP SMS detector (pure Kotlin, unit-testable).
 */

package com.example.scamcallmonitor.detection

data class OtpSmsInfo(
    val code: String,
    /** Amount the code authorises, e.g. "₹4,999", when the SMS states one. */
    val amount: String?,
    /** Short description of what the code is for, when recognisable. */
    val purpose: String?
) {
    /** Code with all but the last two digits hidden, for display on an overlay. */
    val maskedCode: String get() = "•".repeat((code.length - 2).coerceAtLeast(0)) + code.takeLast(2)
}

object OtpDetector {

    private val otpKeywords = Regex(
        "\\b(?:otp|one[- ]time|verification code|security code|passcode|auth(?:entication)? code|login code|" +
            "pin|code|password)\\b|ओटीपी|कोड|सत्यापन",
        RegexOption.IGNORE_CASE
    )

    private val strongKeywords = Regex(
        "\\b(?:otp|one[- ]time|verification code|security code|passcode|auth(?:entication)? code|login code|code)\\b|ओटीपी|कोड",
        RegexOption.IGNORE_CASE
    )

    // "XX1234", "**1234", "ending 1234", "a/c no. ...1234" - card/account tails, never the OTP.
    private val maskedNumberPattern = Regex(
        "(?:[x*]{2,}|\\.{2,}|ending(?: with| in)?\\s?)\\d{3,6}",
        RegexOption.IGNORE_CASE
    )

    // 4–8 digit run not glued to other digits, decimals, currency or thousands separators.
    private val codePattern = Regex("(?<![\\d₹.,/])(\\d{4,8})(?![\\d,]|\\.\\d)")

    private val amountPattern = Regex(
        "(?:rs\\.?|inr|₹)\\s?([\\d,]+(?:\\.\\d{1,2})?)",
        RegexOption.IGNORE_CASE
    )

    private val purposes = listOf(
        Regex("\\b(?:upi|vpa|mpin)\\b", RegexOption.IGNORE_CASE) to "UPI / bank transaction",
        Regex("\\b(?:debit|credit) card\\b|\\btxn\\b|\\btransaction\\b|\\bpurchase\\b", RegexOption.IGNORE_CASE) to "a card payment",
        Regex("\\b(?:login|log in|sign in|net ?banking)\\b", RegexOption.IGNORE_CASE) to "logging in to your account",
        Regex("\\bwhatsapp\\b", RegexOption.IGNORE_CASE) to "registering your WhatsApp on another phone",
        Regex("\\b(?:aadhaar|aadhar|uidai)\\b", RegexOption.IGNORE_CASE) to "Aadhaar verification",
        Regex("\\b(?:beneficiary|payee)\\b", RegexOption.IGNORE_CASE) to "adding a new payee to your bank",
        Regex("\\b(?:sim|port|mnp)\\b", RegexOption.IGNORE_CASE) to "SIM / number change",
    )

    /** Returns OTP details if [body] looks like a one-time-code SMS, else null. */
    fun analyze(body: String): OtpSmsInfo? {
        if (body.isBlank() || !otpKeywords.containsMatchIn(body)) return null

        // Blank out amounts and masked card/account numbers (same length, so offsets stay valid).
        var scrubbed = body
        for (p in listOf(amountPattern, maskedNumberPattern)) {
            scrubbed = p.replace(scrubbed) { " ".repeat(it.value.length) }
        }

        // Prefer the digit run closest to a strong OTP keyword ("OTP is 7721", "482913 is your OTP").
        val anchors = strongKeywords.findAll(scrubbed).map { it.range.first }.toList()
        val candidates = codePattern.findAll(scrubbed).filterNot { looksLikeYear(it.groupValues[1]) }.toList()
            .ifEmpty { codePattern.findAll(scrubbed).toList() }
        val best = if (anchors.isEmpty()) candidates.firstOrNull()
        else candidates.minByOrNull { m -> anchors.minOf { kotlin.math.abs(it - m.range.first) } }
        val code = best?.groupValues?.get(1) ?: return null

        val amount = amountPattern.find(body)?.groupValues?.get(1)?.let { "₹$it" }
        val purpose = purposes.firstOrNull { it.first.containsMatchIn(body) }?.second

        return OtpSmsInfo(code = code, amount = amount, purpose = purpose)
    }

    private fun looksLikeYear(s: String): Boolean = s.length == 4 && s.toInt() in 1990..2099
}
