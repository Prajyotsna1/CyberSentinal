package com.example.scamcallmonitor.detection

import java.net.URI
import java.net.URISyntaxException
import java.net.URLDecoder

enum class PaymentIntent { PAY, RECEIVE, UNSURE }
enum class PaymentAdvice { STOP, VERIFY, ASK }

/** A payment instruction is evidence of direction only. Never retain a payable URI or supplied name. */
class UpiRequest private constructor(val maskedPayee: String, val paise: Long?) {
    fun advice(intent: PaymentIntent) = when (intent) {
        PaymentIntent.RECEIVE -> PaymentAdvice.STOP
        PaymentIntent.PAY -> PaymentAdvice.VERIFY
        PaymentIntent.UNSURE -> PaymentAdvice.ASK
    }

    companion object {
        private val address = Regex("""([a-zA-Z0-9][a-zA-Z0-9._-]{1,254})@([a-zA-Z][a-zA-Z0-9]{1,63})""")
        private val amount = Regex("""[0-9]{1,17}(?:\.[0-9]{1,2})?""")
        private val supported = setOf("pa", "pn", "am", "cu", "tr", "tn", "mc", "tid", "mode", "purpose", "orgid")

        fun parse(value: String): UpiRequest? {
            if (value.length > TextScamChecker.MAX_CHARS) return null
            val uri = try { URI(value.trim()) } catch (_: URISyntaxException) { return null }
            if (!uri.scheme.equals("upi", true) || !uri.rawAuthority.equals("pay", true) ||
                uri.rawPath != "" || uri.rawFragment != null) return null

            val fields = mutableMapOf<String, String>()
            for (part in (uri.rawQuery ?: return null).split('&')) {
                val key = part.substringBefore('=')
                if (key !in supported || key in fields) return null
                val raw = part.substringAfter('=', "")
                if (raw.isEmpty() || '+' in raw) return null
                val decoded = URLDecoder.decode(raw, "UTF-8")
                if (decoded.isBlank() || decoded.any { it.category == CharCategory.FORMAT || it.isISOControl() || it in "%&=;?#\uFFFD" }) return null
                fields[key] = decoded
            }
            if ((fields["cu"] ?: "INR") != "INR") return null
            val (user, bank) = address.matchEntire(fields["pa"] ?: return null)?.destructured ?: return null
            val paise = fields["am"]?.let {
                if (!amount.matches(it)) return null
                try {
                    it.toBigDecimal().movePointRight(2).longValueExact().takeIf { n -> n > 0 } ?: return null
                } catch (_: ArithmeticException) { return null }
            }
            return UpiRequest(user.first() + "•••@" + bank.first() + "•••", paise)
        }
    }
}
