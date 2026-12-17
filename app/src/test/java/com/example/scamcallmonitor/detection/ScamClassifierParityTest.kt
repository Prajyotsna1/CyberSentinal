package com.example.scamcallmonitor.detection

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Proves the Kotlin re-implementation gives the same probabilities as sklearn.
 * Fixture = a model.json exported by ml/train_scam_classifier.py; its `parity_fixtures`
 * hold sklearn's predict_proba for sample texts. Re-export the fixture whenever the
 * training pipeline's feature extraction changes.
 */
class ScamClassifierParityTest {

    private val json: String =
        javaClass.classLoader!!.getResource("scam_model_fixture.json")!!.readText(Charsets.UTF_8)
    private val classifier = ScamClassifier.fromJson(json)

    @Test
    fun probabilitiesMatchSklearn() {
        val fixtures = JSONObject(json).getJSONArray("parity_fixtures")
        assertTrue("fixture has no parity cases", fixtures.length() > 0)
        for (i in 0 until fixtures.length()) {
            val f = fixtures.getJSONObject(i)
            val text = f.getString("text")
            val expected = f.getJSONArray("proba")
            val actual = classifier.predictProba(text)
            for (k in actual.indices) {
                assertEquals("class ${classifier.labels[k]} for \"$text\"", expected.getDouble(k), actual[k], 1e-5)
            }
        }
    }

    @Test
    fun inferenceIsFast() {
        val text = "Sir aapka parcel customs mein ruka hai, OTP bata dijiye warna case file hoga. ".repeat(6)
        repeat(50) { classifier.classify(text) } // warm-up
        val micros = (1..200).map { classifier.classify(text).inferenceMicros }.sorted()
        val p95 = micros[(micros.size * 0.95).toInt()]
        println("ScamClassifier p95 inference: ${p95}us")
        assertTrue("p95 inference ${p95}us exceeds 10ms", p95 < 10_000)
    }

    @Test
    fun riskScoreIsOneMinusBenign() {
        val r = classifier.classify("hello")
        val pBenign = r.probabilities.getValue(ScamClassifier.BENIGN)
        assertEquals(((1 - pBenign) * 100).toInt().toDouble(), r.riskScore.toDouble(), 1.0)
    }
}
