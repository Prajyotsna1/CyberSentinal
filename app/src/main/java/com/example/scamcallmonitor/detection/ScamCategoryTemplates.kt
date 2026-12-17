/*
 * CyberSentinel: UI text for each classifier category (tactic name + explanation shown to the user).
 */

package com.example.scamcallmonitor.detection

data class CategoryTemplate(val tactic: String, val explanation: String)

object ScamCategoryTemplates {
    private val templates = mapOf(
        "courier" to CategoryTemplate(
            "Courier / Parcel Scam",
            "Caller uses a parcel or delivery problem to get a code, fee or personal details. Real couriers never need your OTP and never ask for payment over a call."
        ),
        "kyc_bank" to CategoryTemplate(
            "Bank KYC / Account-Block Scam",
            "Caller pretends to be your bank and threatens to block your account or card. Banks never ask for OTP, PIN or CVV on a call; KYC is done at the branch or in the official app."
        ),
        "digital_arrest" to CategoryTemplate(
            "Fake Police / Illegal Parcel Scam",
            "Caller says a parcel in your name has illegal items (often as a FedEx or DHL message) and passes you to fake police, CBI or customs who threaten arrest. There is no such thing as a 'digital arrest' — real agencies never demand money or keep you on a video call."
        ),
        "loan_lottery" to CategoryTemplate(
            "Loan / Lottery / Refund Bait",
            "Caller promises a prize, loan or refund but asks you to pay or enter a PIN first. You never need to pay or enter your UPI PIN to receive money."
        ),
        "job_task" to CategoryTemplate(
            "Fake Job / Online Task Scam",
            "Caller offers easy money for likes, reviews or tasks, then asks for a deposit. Genuine employers never charge you to work."
        ),
        "investment" to CategoryTemplate(
            "Investment / Trading Scam",
            "Caller promises guaranteed or very high returns. No real investment is guaranteed; fake apps show profits you can never withdraw."
        ),
    )

    fun forLabel(label: String): CategoryTemplate =
        templates[label] ?: CategoryTemplate("Suspicious Call", "This call matches patterns seen in phone fraud. Do not share any code, PIN or money.")
}
