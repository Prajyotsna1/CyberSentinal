package com.example.scamcallmonitor.detection

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineScamScorerTest {

    /** Labeled evaluation set: (transcript, isScam). Mix of English, Hinglish and Devanagari. */
    private val labeled = listOf(
        // --- scams ---
        "Sir your Amazon courier could not be delivered. Please share the 4 digit code just sent to your phone or the shipment will be cancelled." to true,
        "This is ICICI verification desk. Your KYC has expired, your account will be blocked within 15 minutes. Tell me the OTP." to true,
        "I am calling from Mumbai police crime branch. A parcel with drugs in your name was found. You are under digital arrest, do not disconnect." to true,
        "Madam aapka account band ho jayega, jaldi se OTP bata dijiye" to true,
        "Please install AnyDesk app so I can help you get the refund" to true,
        "Congratulations you have won KBC lottery of 25 lakh, pay the processing fee to claim" to true,
        "मैं सीबीआई से बोल रहा हूँ, आपके खिलाफ गिरफ्तार वारंट है, तुरंत पैसे ट्रांसफर करो" to true,
        "आपका केवाईसी अपडेट नहीं है, ओटीपी बताइए वरना खाता बंद हो जाएगा" to true,
        "Customs officer speaking, your parcel has illegal items, pay the fine immediately or legal action will be taken" to true,
        "Sir message mein jo code aaya hoga woh bata dijiye, delivery confirm karni hai" to true,
        "तुमचे खाते बंद होणार आहे, ओटीपी सांगा लगेच" to true,
        "Read me the CVV on the back of your card to verify, and don't tell anyone about this call" to true,
        // --- legitimate ---
        "Hi mom, I will be home late today, can you keep dinner ready" to false,
        "Hello sir, your pizza order is out for delivery and will arrive in 20 minutes" to false,
        "This is HDFC bank. Never share your OTP or PIN with anyone, including bank staff." to false,
        "Are we still meeting at the cafe tomorrow at five?" to false,
        "Bhai kal cricket khelne chalega kya, subah saat baje" to false,
        "Doctor's clinic calling to confirm your appointment on Monday" to false,
        "Your electricity bill has been generated, you can pay online through the official app" to false,
        "Beta khana kha liya? Papa ki tabiyat theek hai" to false,
        "Hello, I'm calling from the school about the parent teacher meeting on Friday" to false,
        "मैं कल सुबह आपके घर आऊँगा, चाय तैयार रखना" to false,
    )

    @Test
    fun evaluationSet_precisionAndRecall() {
        var tp = 0; var fp = 0; var tn = 0; var fn = 0
        val misses = mutableListOf<String>()
        for ((text, isScam) in labeled) {
            val r = OfflineScamScorer.score(text)
            when {
                r.isScam && isScam -> tp++
                r.isScam && !isScam -> { fp++; misses += "FP(${r.score}): $text" }
                !r.isScam && !isScam -> tn++
                else -> { fn++; misses += "FN(${r.score}): $text" }
            }
        }
        val precision = tp.toDouble() / (tp + fp).coerceAtLeast(1)
        val recall = tp.toDouble() / (tp + fn).coerceAtLeast(1)
        println("Offline scorer: TP=$tp FP=$fp TN=$tn FN=$fn precision=%.2f recall=%.2f".format(precision, recall))
        misses.forEach { println("  $it") }

        assertTrue("precision too low: $precision\n$misses", precision >= 0.9)
        assertTrue("recall too low: $recall\n$misses", recall >= 0.9)
    }

    @Test
    fun protectiveOtpWarning_isNotAnOtpRequest() {
        val r = OfflineScamScorer.score("Never share your OTP with anyone. OTP kisi ko mat batana.")
        assertFalse(OfflineScamScorer.Category.OTP_REQUEST in r.matchedCategories)
    }

    @Test
    fun digitalArrest_getsSpecificTactic() {
        val r = OfflineScamScorer.score("This is CBI, there is an arrest warrant against you")
        assertEquals("Fake Police / Illegal Parcel Scam", r.tactic)
        assertEquals("HIGH", r.urgency)
    }

    @Test
    fun emptyTranscript_scoresZero() {
        assertEquals(0, OfflineScamScorer.score("").score)
    }
}
