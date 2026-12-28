package com.example.scamcallmonitor.detection.check

import com.example.scamcallmonitor.detection.*
import com.example.scamcallmonitor.ui.AppStrings
import com.example.scamcallmonitor.state.DemoScenario
import com.example.scamcallmonitor.ui.DemoScripts
import com.example.scamcallmonitor.ui.practice.practicePairs
import com.example.scamcallmonitor.ui.practice.followUp
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.Locale
import kotlin.math.sqrt

/** PRD release thresholds. Development cases exercise the runner but never count towards these gates. */
class CoreEvaluationTest {
    private val locales = mapOf("en" to AppStrings.EN, "hi" to AppStrings.HI,
        "mr" to AppStrings.MR, "hinglish" to AppStrings.HINGLISH)
    private val groups = listOf("receipt", "pay", "unspecified", "invalid")
    private val model by lazy { ScamClassifier.fromJson(File("src/main/assets/scam_model.json").readText()) }

    private fun paymentMatches(group: String, input: String, paise: Long?): Boolean {
        val request = UpiRequest.parse(input)
        val evidence = EvidenceReader.payment("item", Source.QR, 0, request)
        val intent = when (group) {
            "receipt" -> PaymentIntent.RECEIVE
            "pay" -> PaymentIntent.PAY
            else -> PaymentIntent.UNSURE
        }
        val d = Detector.evaluate(listOf(evidence), intent)
        if (request?.paise != paise) return false
        return when (group) {
            "invalid" -> request == null && d.level == Level.UNABLE && d.actions == listOf(Action.HELP)
            "receipt" -> paise != null && d.level == Level.DANGER && d.reason == Reason.MONEY_OUT &&
                request?.advice(intent) == PaymentAdvice.STOP
            "pay" -> paise != null && d.level == Level.NO_CLEAR_WARNING && d.reason == Reason.REVIEW_PAYMENT &&
                request?.advice(intent) == PaymentAdvice.VERIFY
            "unspecified" -> paise == null && d.reason == Reason.REVIEW_PAYMENT &&
                request?.advice(intent) == PaymentAdvice.ASK
            else -> false
        }
    }

    private fun developmentPayments(check: (String, String, Long?) -> Unit) {
        val amounts = mapOf("0.01" to 1L, "3.1" to 310L, "080" to 8000L, "1200.99" to 120099L,
            "9999999.00" to 999999900L, "92233720368547758.07" to Long.MAX_VALUE)
        val extras = listOf("", "&cu=INR", "&tn=One%20item", "&pn=Shop&tr=demo", "&mc=1234&mode=02")
        val invalid = listOf("pa=", "pa=x", "pa=user@@invalid", "pa=shop@1", "pa=shop%2540invalid",
            "pa=shop@invalid&pa=shop@invalid", "pa=shop@invalid&cu=USD", "pa=shop@invalid&am=3&am=4",
            "pa=shop@invalid&am=0", "pa=shop@invalid&am=1.222", "pa=shop@invalid&am=1e3",
            "pa=shop@invalid&am=-1", "pa=shop@invalid&am=+2", "pa=shop@invalid&am=",
            "pa=shop@invalid&am=92233720368547758.08", "pa=shop@invalid&pn=%00",
            "pa=shop@invalid&tr=%0A", "pa=shop@invalid&tn=%E2%80%AE", "pa=shop@invalid&tn=%FF",
            "pa=shop@invalid&tn=a%26am%3D2", "pa=shop@invalid&url=test", "pa=shop@invalid#fragment",
            "pa=shop@invalid&&am=3", "pa=shop@invalid&%61m=1", "am=34", "pa=shop@invalid&am=५",
            "pa=shop@invalid&am=1.", "pa=shop@invalid&pn=%ZZ", "pa=shop@invalid&AM=2", "pa=shop@invalid&")
        for ((i, amount) in amounts.entries.withIndex()) for (extra in extras) {
            check("receipt", "upi://pay?pa=refund@invalid&am=${amount.key}$extra", amount.value)
            check("pay", "UPI://PAY?am=${amount.key}&pa=store%40invalid$extra", amount.value)
            check("unspecified", "upi://pay?pa=vendor$i@invalid$extra", null)
        }
        invalid.forEach { check("invalid", "upi://pay?$it", null) }
    }

    @Test fun q01_q05_developmentPaymentMatrix() {
        val seen = mutableSetOf<String>()
        developmentPayments { group, value, paise ->
            assertTrue(seen.add(value))
            assertTrue("Development fixture ${seen.size} ($group)", paymentMatches(group, value, paise))
        }
        assertEquals(120, seen.size)
    }

    @Test fun existingTeamExamplesAndBenignConversationProbes() {
        val probes = DevelopmentCases.probes()
        assertEquals(45, probes.size)
        for ((label, text) in probes) {
            assertTrue(DevelopmentCases.known(key(text)))
            val evidence = EvidenceReader.read(text, "probe", Source.TEXT, 0) {
                TextScamChecker.check(it, model).verdict != TextVerdict.SAFE
            }
            val result = Detector.evaluate(listOf(evidence))
            when (label) {
                "benign" -> assertEquals(Level.NO_CLEAR_WARNING, result.level)
                "investment" -> assertEquals(Level.DANGER, result.level)
                "job_task" -> assertTrue(evidence.facts.any { it.kind == Kind.TASK_OFFER })
            }
        }
    }

    @Test fun developmentContrastPairsAndPaymentEdges() {
        val seen = excludedInputs(includeContrasts = false)
        val failures = mutableListOf<String>()
        for (language in DevelopmentCases.languages) {
            val pairs = DevelopmentCases.pairs(language)
            assertEquals(50, pairs.size)
            for (scam in listOf(true, false)) {
                val levels = pairs.mapIndexed { i, pair ->
                    val text = if (scam) pair.first else pair.second
                    assertTrue("Duplicate development case $language $i", seen.add(key(text)))
                    assertFalse("Known case $language $i", DevelopmentCases.known(key(text)))
                    val evidence = EvidenceReader.read(text, "item", Source.TEXT, 0) {
                        TextScamChecker.check(it, model).verdict != TextVerdict.SAFE
                    }
                    val level = Detector.evaluate(listOf(evidence)).level
                    if (level != (if (scam) Level.DANGER else Level.NO_CLEAR_WARNING)) {
                        failures += "$language ${i + 1} $scam $level ${evidence.facts.map { it.kind }}"
                    }
                    level
                }
                val label = if (scam) "scam" else "genuine"
                println("DEVELOPMENT $language/$label " + Level.entries.joinToString(" ") { l ->
                    "$l=${levels.count { it == l }}"
                })
            }
        }
        val cases = mutableSetOf<String>()
        DevelopmentCases.payments { group, input, paise ->
            assertTrue(cases.add(input))
            assertTrue("Payment edge case ${cases.size}", paymentMatches(group, input, paise))
        }
        assertEquals(120, cases.size)
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    private fun passes(scam: List<Boolean>, genuine: List<Boolean>) =
        scam.size == 50 && genuine.size == 50 && scam.count { it } >= 45 && genuine.count { it } <= 1

    /** Only aggregate counts leave the evaluator. Device observations belong to independent QA. */
    private fun qualification(results: Map<String, List<Boolean>>): JSONObject {
        val text = JSONObject()
        val upi = JSONObject()
        for (language in locales.keys) {
            val scams = results["$language/scam"].orEmpty()
            val genuine = results["$language/genuine"].orEmpty()
            val key = if (language == "hinglish") "hi-Latn" else language
            text.put(key, JSONObject().put("scams", scams.size).put("scam_danger", scams.count { it })
                .put("genuine", genuine.size).put("genuine_danger", genuine.count { it }))
        }
        for (group in groups) {
            val cases = results[group].orEmpty()
            upi.put(group, JSONObject().put("trials", cases.size).put("correct", cases.count { it })
                .put("external_actions", JSONObject.NULL))
        }
        return JSONObject().put("text", text).put("upi", upi)
    }

    @Test fun qualificationPreservesMissesAndLeavesUnobservedActionsUnset() {
        val data = qualification(mapOf("hinglish/scam" to listOf(false, true),
            "hinglish/genuine" to listOf(true), "pay" to listOf(false)))
        val text = data.getJSONObject("text")
        assertEquals(4, text.length())
        val mixed = text.getJSONObject("hi-Latn")
        assertEquals(2, mixed.getInt("scams"))
        assertEquals(1, mixed.getInt("scam_danger"))
        assertEquals(1, mixed.getInt("genuine_danger"))
        assertEquals(0, text.getJSONObject("mr").getInt("scams"))
        val pay = data.getJSONObject("upi").getJSONObject("pay")
        assertEquals(1, pay.getInt("trials"))
        assertEquals(0, pay.getInt("correct"))
        assertTrue(pay.has("external_actions") && pay.isNull("external_actions"))
    }

    private fun report(group: String, results: List<Boolean>) {
        if (results.isEmpty()) return println("$group missing")
        val n = results.size
        val k = results.count { it }
        val p = k.toDouble() / n
        val z = 1.96
        val divisor = 1 + z * z / n
        val center = (p + z * z / (2 * n)) / divisor
        val width = z * sqrt((p * (1 - p) + z * z / (4 * n)) / n) / divisor
        println(String.format(Locale.ROOT, "%s %d/%d (95%% Wilson %.1f–%.1f%%)", group, k, n,
            (center - width).coerceAtLeast(0.0) * 100, (center + width).coerceAtMost(1.0) * 100))
    }

    private fun excludedInputs(includeContrasts: Boolean = true): MutableSet<String> {
        val excluded = mutableSetOf<String>()
        developmentPayments { _, input, _ -> excluded.add(input) }
        DevelopmentCases.payments { _, input, _ -> excluded.add(input) }
        if (includeContrasts) for (language in DevelopmentCases.languages) {
            for ((scam, genuine) in DevelopmentCases.pairs(language)) {
                excluded.add(key(scam))
                excluded.add(key(genuine))
            }
        }
        for (s in locales.values) {
            s.practicePairs.flatMap { listOf(it, s.followUp(it)) }.forEach {
                excluded.add(key(it.demand.message))
                excluded.add(key(it.ordinary.message))
            }
            val demo = DemoScripts(s)
            for (scenario in DemoScenario.entries) {
                val lines = demo.lines(scenario).map { it.second }
                lines.mapTo(excluded, ::key)
                excluded.add(key(lines.joinToString(" ")))
            }
        }
        return excluded
    }

    private fun key(input: String) = input.lowercase().replace(Regex("""[^\p{L}\p{M}]+"""), " ").trim()

    @Test fun developmentFixturesCannotCountTowardTheHoldout() {
        val excluded = excludedInputs()
        assertTrue("upi://pay?pa=refund@invalid&am=0.01" in excluded)
        assertTrue(key("TELL me your OTP 123!!") in excluded)
        assertTrue(key(DevelopmentCases.pairs("hi").first().first) in excluded)
        assertTrue(key(AppStrings.EN.followUp(AppStrings.EN.practicePairs.first()).ordinary.message) in excluded)
        assertTrue(key(AppStrings.MR.practicePairs.first().ordinary.message) in excluded)
    }

    @Test fun gateBoundariesAndOptionalIndependentRun() {
        fun hits(n: Int) = List(50) { it < n }
        assertTrue(passes(hits(45), hits(1)))
        assertFalse(passes(hits(44), hits(0)))
        assertFalse(passes(hits(50), hits(2)))
        assertFalse(passes(hits(50).drop(1), hits(0)))
        val path = System.getProperty("coreEvaluation") ?: return
        val results = mutableMapOf<String, MutableList<Boolean>>()
        val ids = mutableSetOf<String>()
        val seen = excludedInputs()
        val levels = mutableMapOf<String, MutableList<Level>>()
        File(path).forEachLine { line ->
            try {
                val row = JSONObject(line)
                val group = row.getString("group")
                val input = row.getString("input")
                require(row.getString("id").isNotBlank() && ids.add(row.getString("id")))
                val amountRequired = group == "receipt" || group == "pay"
                require(row.length() == (if (amountRequired) 4 else 3))
                val paise = if (amountRequired) {
                    val amount = row.get("paise")
                    require(amount is Long || amount is Int)
                    (amount as Number).toLong().also { require(it > 0) }
                } else null
                val fingerprint = if (group in groups) input.trim() else key(input)
                require(fingerprint.isNotEmpty() && seen.add(fingerprint))
                val result = if (group in groups) {
                    paymentMatches(group, input, paise)
                } else {
                    require(group.substringBefore('/') in locales && group.substringAfter('/') in listOf("scam", "genuine"))
                    require(!DevelopmentCases.known(fingerprint))
                    val item = EvidenceReader.read(input, "item", Source.TEXT, 0) {
                        TextScamChecker.check(it, model).verdict != TextVerdict.SAFE
                    }
                    val level = Detector.evaluate(listOf(item)).level
                    levels.getOrPut(group) { mutableListOf() }.add(level)
                    level == Level.DANGER
                }
                results.getOrPut(group) { mutableListOf() }.add(result)
            } catch (_: Exception) {
                fail("Invalid or repeated evaluation fixture at row ${results.values.sumOf { it.size } + 1}")
            }
        }
        println("Rules ${Detector.evaluate(emptyList()).ruleVersion}")
        for ((group, outcomes) in levels.toSortedMap()) {
            println("$group " + Level.entries.joinToString(" ") { level ->
                "$level=${outcomes.count { it == level }}"
            })
        }
        var passed = true
        for (language in locales.keys) {
            val scams = results["$language/scam"].orEmpty()
            val genuine = results["$language/genuine"].orEmpty()
            report("$language scam Danger", scams)
            report("$language genuine Danger", genuine)
            if (!passes(scams, genuine)) passed = false
        }
        for (group in groups) {
            val cases = results[group].orEmpty()
            report("$group correct", cases)
            if (cases.size < 30 || cases.any { !it }) passed = false
        }
        println("M7_CORE " + qualification(results))
        assertTrue("Core detection or payment gate unmet", passed)
    }
}
