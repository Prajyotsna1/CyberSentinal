package com.example.scamcallmonitor.detection.check

import org.json.JSONObject
import java.security.MessageDigest

/** Synthetic contrast pairs, ordered by scenario family. Never use as independent evidence. */
internal object DevelopmentCases {
    private val corpus by lazy {
        val file = requireNotNull(javaClass.getResourceAsStream("/build53/corpus.json"))
        JSONObject(file.bufferedReader().use { it.readText() })
    }

    private val fingerprints by lazy {
        val entries = corpus.getJSONArray("known")
        List(entries.length()) { entries.getString(it) }.toSet()
    }

    fun known(key: String): Boolean =
        MessageDigest.getInstance("SHA-256").digest(key.toByteArray()).toHexString() in fingerprints

    fun probes(): List<Pair<String, String>> {
        val rows = corpus.getJSONArray("probes")
        return List(rows.length()) { i ->
            val pair = rows.getJSONArray(i)
            pair.getString(0) to pair.getString(1)
        }
    }

    val languages = listOf("en", "hi", "mr", "hinglish")
    fun pairs(language: String) = requireNotNull(javaClass.getResourceAsStream("/build53/messages/$language.txt"))
        .bufferedReader().useLines { rows ->
            rows.map { line ->
                val parts = line.split('|')
                require(parts.size == 2 && parts.none(String::isBlank))
                parts[0] to parts[1]
            }.toList()
        }

    fun payments(check: (String, String, Long?) -> Unit) {
        val amounts = listOf("00.07" to 7L, "10" to 1000L, "96.5" to 9650L,
            "999.99" to 99999L, "12345678901234567.89" to 1234567890123456789L)
        val extras = listOf("&cu=INR", "&tn=Test%20memo", "&tr=TEST&mode=01",
            "&pn=%E0%A4%A8%E0%A4%AE", "&tid=abc&orgid=TEST", "&purpose=00&mc=0000")
        amounts.forEachIndexed { i, (amount, paise) ->
            for (extra in extras) {
                check("receipt", "upi://pay?pa=sample-$i%40invalid$extra&am=$amount", paise)
                check("pay", "UPI://PAY?am=$amount$extra&pa=demo.$i@invalid", paise)
                check("unspecified", "upi://pay?pa=test_$i@invalid$extra", null)
            }
        }
        val prefix = "upi://pay?pa=demo@invalid"
        listOf("&am=000", "&am=.50", "&am=1,00", "&am=1.000", "&am=2e2", "&am=%20",
            "&am=%2B2", "&am=92233720368547758.08", "&am=२.००", "&am=1&am=1", "&cu=inr",
            "&cu=INR&cu=INR", "&cu=%00", "&tn=%E2%80%8B", "&tn=%0D", "&pn=%23", "&pn=%3F",
            "&pn=%3D", "&tr=%3B", "&tn=%26am%3D1", "&tn=%2526", "&pa=demo@invalid",
            "&pn=A+B", "&refUrl=test", "&%70a=test@invalid", "#", "&&tn=memo", "&am", "&am=-0.01",
            "&pn=%C0%AF").forEach { check("invalid", prefix + it, null) }
    }
}
