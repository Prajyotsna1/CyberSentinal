package com.example.scamcallmonitor.history

enum class IncidentCategory {
    COURIER, BANK_KYC, FAKE_POLICE, LOAN_LOTTERY, JOB_TASK, INVESTMENT, OTP_DURING_CALL, OTHER;

    companion object {
        private fun has(t: String, vararg words: String) = words.any { it in t }

        fun of(scamType: String): IncidentCategory {
            val t = scamType.lowercase()
            return when {
                has(t, "received during call", "during this call", "otp arrived") -> OTP_DURING_CALL
                has(t, "police", "arrest", "cbi", "customs", "illegal", "narcotic", "extortion", "law enforcement") -> FAKE_POLICE
                has(t, "courier", "parcel", "delivery", "shipment") -> COURIER
                has(t, "kyc", "bank", "account", "card", "upi") -> BANK_KYC
                has(t, "lottery", "loan", "prize", "refund", "kbc", "cashback") -> LOAN_LOTTERY
                has(t, "job", "task", "work from home", "hiring") -> JOB_TASK
                has(t, "invest", "trading", "stock", "crypto") -> INVESTMENT
                else -> OTHER
            }
        }
    }
}
