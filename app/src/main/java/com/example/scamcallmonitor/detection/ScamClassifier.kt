/*
 * CyberSentinel: On-device scam classifier (our own trained model).
 *
 * Loads assets/scam_model.json produced by ml/train_scam_classifier.py and reproduces sklearn's
 *   TfidfVectorizer(analyzer="char_wb", ngram_range=(2,5), lowercase=True, sublinear_tf=True, norm="l2")
 *   + multinomial LogisticRegression.predict_proba
 * exactly, so on-device probabilities match the Colab notebook (verified by ScamClassifierParityTest).
 *
 * The model maths are pure Kotlin; only [ScamClassifierHolder.loadFromAssets] touches Android.
 */

package com.example.scamcallmonitor.detection

import android.content.Context
import com.example.scamcallmonitor.utils.AppLogger
import org.json.JSONObject
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class ClassifierResult(
    val label: String,
    /** Probability of [label] (0..1). */
    val confidence: Double,
    /** Probability the text is any scam class = 1 - P(benign), as a 0..100 risk score. */
    val riskScore: Int,
    val probabilities: Map<String, Double>,
    val inferenceMicros: Long
) {
    val isBenign: Boolean get() = label == ScamClassifier.BENIGN
}

class ScamClassifier private constructor(
    val labels: List<String>,
    private val benignIndex: Int,
    private val ngramMin: Int,
    private val ngramMax: Int,
    private val lowercase: Boolean,
    private val sublinearTf: Boolean,
    private val vocabulary: HashMap<String, Int>,
    private val idf: DoubleArray,
    /** Feature-major: weights[j * nClasses + k]. */
    private val weights: DoubleArray,
    private val intercept: DoubleArray,
    /** Raw metrics block from training (for the evaluation screen). */
    val metricsJson: JSONObject?
) {
    private val nClasses = labels.size
    val featureCount: Int get() = idf.size

    companion object {
        const val BENIGN = "benign"
        private const val FORMAT = "cybersentinel-tfidf-lr-v1"

        fun fromJson(json: String): ScamClassifier {
            val root = JSONObject(json)
            require(root.optString("format") == FORMAT) { "Unsupported model format: ${root.optString("format")}" }
            require(root.optString("analyzer") == "char_wb") { "Only analyzer=char_wb is supported" }
            require(root.optString("norm") == "l2") { "Only norm=l2 is supported" }

            val labelsArr = root.getJSONArray("labels")
            val labels = List(labelsArr.length()) { labelsArr.getString(it) }
            val benignLabel = root.optString("benign_label", BENIGN)

            val vocabObj = root.getJSONObject("vocabulary")
            val vocab = HashMap<String, Int>(vocabObj.length() * 2)
            val keys = vocabObj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                vocab[k] = vocabObj.getInt(k)
            }

            val idfArr = root.getJSONArray("idf")
            val idf = DoubleArray(idfArr.length()) { idfArr.getDouble(it) }
            val wArr = root.getJSONArray("weights")
            val weights = DoubleArray(wArr.length()) { wArr.getDouble(it) }
            val bArr = root.getJSONArray("intercept")
            val intercept = DoubleArray(bArr.length()) { bArr.getDouble(it) }

            require(weights.size == idf.size * labels.size) {
                "weights size ${weights.size} != features ${idf.size} x classes ${labels.size}"
            }
            require(intercept.size == labels.size) { "intercept size mismatch" }

            return ScamClassifier(
                labels = labels,
                benignIndex = labels.indexOf(benignLabel),
                ngramMin = root.getInt("ngram_min"),
                ngramMax = root.getInt("ngram_max"),
                lowercase = root.optBoolean("lowercase", true),
                sublinearTf = root.optBoolean("sublinear_tf", true),
                vocabulary = vocab,
                idf = idf,
                weights = weights,
                intercept = intercept,
                metricsJson = root.optJSONObject("metrics")
            )
        }
    }

    fun predictProba(text: String): DoubleArray {
        // 1. Term counts over vocabulary n-grams.
        val counts = HashMap<Int, Int>()
        forEachCharWbNgram(if (lowercase) text.lowercase() else text) { gram ->
            vocabulary[gram]?.let { idx -> counts[idx] = (counts[idx] ?: 0) + 1 }
        }

        // 2. TF-IDF with sublinear tf, then L2 normalisation.
        val features = IntArray(counts.size)
        val values = DoubleArray(counts.size)
        var i = 0
        var sumSq = 0.0
        for ((idx, c) in counts) {
            val tf = if (sublinearTf) 1.0 + ln(c.toDouble()) else c.toDouble()
            val v = tf * idf[idx]
            features[i] = idx; values[i] = v; sumSq += v * v; i++
        }
        val norm = if (sumSq > 0) sqrt(sumSq) else 1.0

        // 3. Linear scores + softmax.
        val z = intercept.copyOf()
        for (n in features.indices) {
            val v = values[n] / norm
            val base = features[n] * nClasses
            for (k in 0 until nClasses) z[k] += v * weights[base + k]
        }
        val max = z.max()
        var sum = 0.0
        for (k in z.indices) { z[k] = exp(z[k] - max); sum += z[k] }
        for (k in z.indices) z[k] /= sum
        return z
    }

    fun classify(text: String): ClassifierResult {
        val start = System.nanoTime()
        val p = predictProba(text)
        val micros = (System.nanoTime() - start) / 1000
        val best = p.indices.maxBy { p[it] }
        val pBenign = if (benignIndex >= 0) p[benignIndex] else 0.0
        return ClassifierResult(
            label = labels[best],
            confidence = p[best],
            riskScore = ((1.0 - pBenign) * 100).roundToInt().coerceIn(0, 100),
            probabilities = labels.indices.associate { labels[it] to p[it] },
            inferenceMicros = micros
        )
    }

    /**
     * Mirrors sklearn's `_char_wb_ngrams`: split on whitespace, pad each word with one space,
     * emit n-grams for n in [min, max]; a padded word shorter than n is emitted once and stops.
     * Works on code points so non-BMP characters count as one char, like Python strings.
     */
    private inline fun forEachCharWbNgram(text: String, emit: (String) -> Unit) {
        for (word in splitWhitespace(text)) {
            val cps = IntArray(word.codePointCount(0, word.length) + 2)
            cps[0] = ' '.code
            var ci = 1
            var off = 0
            while (off < word.length) {
                val cp = word.codePointAt(off)
                cps[ci++] = cp
                off += Character.charCount(cp)
            }
            cps[ci] = ' '.code
            val wLen = cps.size

            for (n in ngramMin..ngramMax) {
                var offset = 0
                emit(String(cps, offset, minOf(n, wLen - offset)))
                while (offset + n < wLen) {
                    offset++
                    emit(String(cps, offset, minOf(n, wLen - offset)))
                }
                if (offset == 0) break // short word counted once
            }
        }
    }

    /** Python str.split(): split on runs of Unicode whitespace, dropping empties. */
    private fun splitWhitespace(text: String): List<String> {
        val out = ArrayList<String>()
        var start = -1
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            val ws = Character.isWhitespace(cp) || Character.isSpaceChar(cp)
            if (ws) {
                if (start >= 0) { out.add(text.substring(start, i)); start = -1 }
            } else if (start < 0) {
                start = i
            }
            i += Character.charCount(cp)
        }
        if (start >= 0) out.add(text.substring(start))
        return out
    }
}

/** App-wide instance, loaded once in the background. Null until loaded or if no model is bundled. */
object ScamClassifierHolder {
    const val ASSET_NAME = "scam_model.json"

    @Volatile var classifier: ScamClassifier? = null
        private set

    fun loadFromAssets(context: Context) {
        if (classifier != null) return
        try {
            val start = System.currentTimeMillis()
            val json = context.assets.open(ASSET_NAME).bufferedReader(Charsets.UTF_8).use { it.readText() }
            val model = ScamClassifier.fromJson(json)
            classifier = model
            AppLogger.i(
                "SCAM_CLASSIFIER",
                "Loaded on-device classifier: ${model.labels.size} classes, ${model.featureCount} features " +
                    "in ${System.currentTimeMillis() - start}ms"
            )
        } catch (e: java.io.FileNotFoundException) {
            AppLogger.w("SCAM_CLASSIFIER", "No $ASSET_NAME in assets - using keyword rules only. Run ml/train_scam_classifier.py --install")
        } catch (e: Exception) {
            AppLogger.e("SCAM_CLASSIFIER", "Failed to load $ASSET_NAME: ${e.message}", e)
        }
    }
}
