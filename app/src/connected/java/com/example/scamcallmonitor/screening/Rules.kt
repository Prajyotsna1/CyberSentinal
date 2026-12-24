package com.example.scamcallmonitor.screening

import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicBoolean

internal enum class Rule { ALLOW, BLOCK }

/** Only compare a whole international number. Never guess a country from the UI language. */
internal fun internationalNumber(input: String): String? {
    if (input.length !in 9..32 || !input.matches(Regex("\\+[0-9]+(?:[ -][0-9]+)*"))) return null
    val number = input.replace(" ", "").replace("-", "")
    return number.takeIf { it.matches(Regex("\\+[1-9][0-9]{7,14}")) }
}

internal data class Rules(
    val enabled: Boolean = false,
    val automatic: Boolean = false,
    val entries: Map<String, Rule> = emptyMap()
) {
    init {
        require(!automatic || enabled)
        require(entries.keys.all { internationalNumber(it) == it })
    }

    fun off() = copy(enabled = false, automatic = false)

    fun edit(original: String?, number: String, rule: Rule): Rules {
        require(original == null || original in entries)
        require(original == number || number !in entries)
        val remaining = if (original == null) entries else entries - original
        return copy(entries = remaining + (number to rule))
    }

    fun remove(number: String) = copy(entries = entries - number)

    fun reject(number: String?, eligible: Boolean, roleHeld: Boolean): Boolean =
        eligible && roleHeld && enabled && automatic && number != null && entries[number] == Rule.BLOCK

    fun encode(version: Int): ByteArray {
        val array = JSONArray()
        entries.forEach { (number, rule) -> array.put(JSONArray().put(number).put(rule.name)) }
        return JSONObject().put("version", version).put("enabled", enabled)
            .put("automatic", automatic).put("rules", array).toString().toByteArray()
    }

    companion object {
        fun decode(bytes: ByteArray, version: Int): Rules {
            val json = JSONObject(bytes.toString(Charsets.UTF_8))
            val list = json.getJSONArray("rules")
            val entries = mutableMapOf<String, Rule>()
            for (i in 0 until list.length()) {
                val pair = list.getJSONArray(i)
                require(pair.length() == 2)
                val number = pair.get(0) as String
                val rule = Rule.valueOf(pair.get(1) as String)
                // Even a conflicting persisted pair must never turn an allow into a block.
                if (entries[number] != Rule.ALLOW) entries[number] = rule
            }
            val rules = Rules(json.get("enabled") as Boolean, json.get("automatic") as Boolean, entries)
            return if (json.get("version") == version) rules else rules.off()
        }
    }
}

/** The watchdog and the completed lookup race for one response to the original callback. */
internal class ScreeningReply(
    private val deadline: Long,
    private val now: () -> Long,
    private val respond: (Boolean) -> Unit
) {
    private val sent = AtomicBoolean()
    fun finish(block: Boolean) {
        if (sent.compareAndSet(false, true)) respond(block && now() < deadline)
    }
}
