package com.example.scamcallmonitor.detection

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.json.JSONArray
import org.junit.Test
import java.io.File

/**
 * Checks the model actually bundled in the APK (app/src/main/assets/scam_model.json):
 * Kotlin matches sklearn on its own fixtures, and the production alert rule (model + keyword
 * safety net) is never worse than keyword rules alone on the hand-labelled outside sentences.
 */
class ShippedModelTest {

    private val asset = File("src/main/assets/scam_model.json") // Gradle runs unit tests from app/

    private fun load(): Pair<String, ScamClassifier> {
        assertTrue("missing shipped model", asset.exists())
        val json = asset.readText(Charsets.UTF_8)
        return json to ScamClassifier.fromJson(json)
    }

    @Test
    fun shippedModel_matchesSklearn() {
        val (json, clf) = load()
        assertTrue("test data in the app", !JSONObject(json).has("parity_fixtures"))
        val fixtures = JSONArray(javaClass.classLoader!!.getResource("shipped_parity.json")!!.readText())
        assertTrue(fixtures.length() >= 15)
        for (i in 0 until fixtures.length()) {
            val f = fixtures.getJSONObject(i)
            val expected = f.getJSONArray("proba")
            val actual = clf.predictProba(f.getString("text"))
            for (k in actual.indices) assertEquals(expected.getDouble(k), actual[k], 1e-5)
        }
    }

    @Test
    fun hybridDecision_notWorseThanRulesAlone() {
        val (_, clf) = load()
        var tp = 0; var fp = 0; var fn = 0
        val log = mutableListOf<String>()
        for ((text, isScam) in OUTSIDE_SET) {
            val d = HybridScamDecision.decide(clf.classify(text), OfflineScamScorer.score(text))
            when {
                d.isScam && isScam -> tp++
                d.isScam && !isScam -> { fp++; log += "FP ${d.score} ${d.source}: $text" }
                !d.isScam && isScam -> { fn++; log += "FN ${d.score}: $text" }
            }
            // Non-scam decisions must never reach the UI's red threshold (50).
            if (!d.isScam) assertTrue("amber leak ${d.score}: $text", d.score < 50)
        }
        println("Hybrid (shipped model + safety net): TP=$tp FP=$fp FN=$fn")
        log.forEach { println("  $it") }
        assertEquals("missed scams:\n$log", 0, fn)
        assertEquals("false alarms:\n$log", 0, fp)
    }

    companion object {
        // Same labelled sentences as OfflineScamScorerTest (written independently of all training data).
        val OUTSIDE_SET = listOf(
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
    }
}
