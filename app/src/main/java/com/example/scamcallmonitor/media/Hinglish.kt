package com.example.scamcallmonitor.media

import com.example.scamcallmonitor.detection.TextScamChecker
import java.text.Normalizer

/** Recover familiar English spellings only on the user-selected mixed-language path.
 * Match whole spoken terms, never complete a sentence or consult a warning score. */
internal object Hinglish {
    private val tokens = Regex("""[\p{L}\p{M}\p{N}\u200c\u200d]+""")
    private val hindi = Regex("""[अ-हक़-य़]""")
    private val separate = setOf("न", "मत", "नहीं", "नही", "ना", "नका", "नको", "नाही", "नये")
    private val letter = Regex("[a-zA-Z]")
    private val vowel = Regex("[ािीुूृेैोॉौॅ्]")
    private val latinEdge = Regex("""(?<=[a-zA-Z])(?=[अ-ह])|(?<=[\u0900-\u097f])(?=[a-zA-Z])""")

    // English loanwords have no unique vowel length or nukta convention.
    // These folds apply to dictionary keys only, never to the displayed Hindi.
    private fun key(word: String) = Normalizer.normalize(word, Normalizer.Form.NFC)
        .replace("़", "").replace("\u200c", "").replace("\u200d", "")
        .replace('ी', 'ि').replace('ू', 'ु').replace('ँ', 'ं')
        .replace('ॉ', 'ो').replace('ॅ', 'ै')

    private val names = listOf("ए", "बी", "सी", "डी", "ई", "एफ", "जी", "एच", "आई", "जे", "के", "एल", "एम",
        "एन", "ओ", "पी", "क्यू", "आर", "एस", "टी", "यू", "वी", "डब्ल्यू", "एक्स", "वाई", "जेड")
    private val initials = listOf(
        "API", "APK", "AI", "OTP", "UPI", "ATM", "KYC", "SMS", "SIM", "CVV",
        "QR", "ID", "IFSC", "NEFT", "IMPS", "RTGS", "RBI", "IT", "IP", "OS",
        "PC", "UI", "UX", "PDF", "USB", "URL", "CPU", "GPU", "RAM", "DNS",
        "VPN", "LAN", "GPS", "HTML", "CSS", "HTTP", "HTTPS", "SQL", "CSV", "XML",
        "PHP", "JS", "JDK", "IDE", "ML", "SDK", "QGIS", "HD", "TV", "AC",
        "AWS", "IoT", "CD", "DVD", "JVM", "PNG", "JPG", "TXT", "FTP", "SSH",
        "SSL", "TLS", "NFC", "UAT", "DB", "DBMS", "PPT", "MS", "ERP", "CRM",
        "ISP", "TCP", "LCD", "LED", "POS", "EMI", "GST", "PAN", "UID",
        "CLI", "JRE", "DOM", "JSP", "JWT", "REST", "RPC",
        "RDBMS", "MVC", "NPM", "GCC", "IDEA", "BPO", "SMTP", "ASCII", "SSD",
        "HDD", "GUI", "HDMI", "LDAP", "YAML", "CRUD", "OOP",
    )
    private val exact = mutableMapOf<String, String>()
    private val skeletons = mutableMapOf<String, String?>()

    // In longer loanwords the reader can alternate between /b/ and /v/ or
    // double a consonant. Only an unambiguous dictionary match can be used.
    private fun consonants(form: String): String = buildString {
        for (c in vowel.replace(form, "").replace('ब', 'व')) {
            if (lastOrNull() != c) append(c)
        }
    }

    private fun register(spoken: String, result: String, allowVariation: Boolean = false) {
        val form = key(spoken)
        val existing = exact.put(form, result)
        check(existing == null || existing == result) { "Ambiguous Hinglish spelling: $spoken" }
        if (allowVariation) {
            val root = consonants(form)
            // At least four consonants in order. Never guess short words, initials,
            // credentials, amount words or instructions from approximate sounds.
            if (root.length >= 4) {
                skeletons[root] = if (root !in skeletons || skeletons[root] == result) result else null
            }
        }
    }

    init {
        for (display in initials) {
            val spelling = display.uppercase()
            val spoken = spelling.map { names[it - 'A'] }
            register(spoken.joinToString(""), display)
            if ("एच" in spoken) {
                for (variant in listOf("हेच", "हैच", "ऐच")) {
                    register(spoken.joinToString("").replace("एच", variant), display)
                }
            }
            // A code switch can occur between any two letters of an initialism.
            for (mask in 1 until (1 shl spelling.length) - 1) {
                register(spelling.indices.joinToString("") { i ->
                    if (mask and (1 shl i) != 0) spelling[i].toString() else spoken[i]
                }, display)
            }
        }
        for (line in EnglishSpellings.entries.lineSequence()) {
            if (line.isBlank()) continue
            val fields = line.trim().split(' ')
            val name = fields.first()
            for (value in fields.drop(1)) {
                register(value, name.removePrefix("~").replace('_', ' '), name.startsWith("~"))
            }
        }
    }

    private fun lookup(str: String): String? {
        if (str.length > 40 || !hindi.containsMatchIn(str)) return null
        val form = key(str.uppercase())
        exact[form]?.let { return it }
        return skeletons[consonants(form)]
    }

    // Only a literal Latin word or a whole, known loanword warrants the
    // short mixed-speech retry. Approximate and contextual guesses cannot.
    fun hasEnglishWord(line: String): Boolean = tokens.findAll(line).any {
        val word = it.value
        word.length in 2..40 && (word.all { c -> c in 'A'..'Z' || c in 'a'..'z' } ||
            key(word.uppercase()) in exact)
    }

    // A noisy syllable is not enough to infer a short English word. Require
    // independent vocabulary in the same spoken phrase. Stop at punctuation
    // and never consume nearby Hindi words or a refusal as part of a name.
    private val beforeIn = setOf("styling", "design", "programming", "coding", "development", "testing")
    private fun contextual(value: String, nearby: (Int) -> String?): String? {
        if (value.length > 40 || !hindi.containsMatchIn(value)) return null
        val form = key(value)
        fun has(vararg forms: String) = (-4..4).any { it != 0 && nearby(it) in forms }
        return when (form) {
            "फाए", "खाइल" -> if (has("server", "folder", "document") &&
                has("API", "upload", "download", "save")) "file" else null
            "डुबि", "टुबि" -> if (nearby(1) == "में" &&
                has("variable", "variables", "programming", "class", "script")) "Ruby" else null
            "होतिपि", "होटिपि" -> if (nearby(-1) in setOf("अपना", "अपनी", "आपका", "मेरा") &&
                (1..4).any { nearby(it) == "share" }) "OTP" else null
            "इन" -> if (nearby(-1) in beforeIn &&
                nearby(1)?.firstOrNull()?.isUpperCase() == true) "in" else null
            "आ", "अ" -> if (nearby(-1) in setOf("opening", "create", "open") &&
                nearby(1) in setOf("savings", "bank", "file", "folder", "project")) "a" else null
            "ऑफ", "ओफ" -> if (nearby(-1) in setOf("table", "list", "features", "type", "types")) "of" else null
            "विद" -> if (nearby(1) in setOf("views", "Java", "Python", "JavaScript")) "with" else null
            "प्योर" -> if (nearby(1) == "virtual") "pure" else null
            else -> if (form.startsWith("इन") && nearby(-1) in beforeIn) {
                // A preposition may be attached to a spelled name.
                exact[form.drop(2)]?.takeIf { it in initials }?.let { "in $it" }
            } else null
        }
    }

    private data class Term(val start: Int, val end: Int, val original: String, val english: String?)

    private val common = setOf("variable", "variables", "typing", "video", "wallet")
    private val gloss = setOf("यानि", "यानी", "अर्थात", "अर्थात्", "मतलब")
    private val banking = setOf("account", "bank", "savings", "credit", "debit", "card")
    private val instruction = setOf("tutorial", "upload", "script", "file", "files", "data", "load",
        "console", "command", "commands", "Python", "plot")
    private val codeContext = setOf("extension", "script", "scripts", "server", "dot", "code", "file", "upload")
    private val noisyPhp = Regex("पि(?:जि?|हि?)एचपि(?:जि?)?")

    private fun parse(line: String): List<Term> {
        val pieces = tokens.findAll(line).toList()
        val terms = mutableListOf<Term>()
        var index = 0
        while (index < pieces.size) {
            val part = pieces[index]
            var end = index
            var replacement: String? = null
            val joined = StringBuilder()
            for (i in index until minOf(index + 5, pieces.size)) {
                val piece = pieces[i]
                if (piece.value in separate) break
                if (i > index && line.substring(pieces[i-1].range.last + 1, piece.range.first)
                        .any { it != ' ' && it != '\t' }) break
                if (piece.value.length > 40 || joined.length + piece.value.length > 40) break
                joined.append(piece.value)
                val word = if (i == index) lookup(piece.value)
                    else if (hindi.containsMatchIn(joined)) exact[key(joined.toString().uppercase())] else null
                if (word != null) {
                    replacement = word
                    end = i
                } else if (joined.length >= 7 && joined.startsWith("प") && noisyPhp.matches(key(joined.toString()))) {
                    val before = pieces.getOrNull(index - 1)
                    val after = pieces.getOrNull(i + 1)
                    if ((before != null && lookup(before.value) in codeContext &&
                                horizontalSpace(line, before.range.last + 1, part.range.first)) ||
                        (after != null && lookup(after.value) in codeContext &&
                                horizontalSpace(line, piece.range.last + 1, after.range.first))) {
                        replacement = "PHP"
                        end = i
                    }
                }
                // Adjacent Hindi words may be joined only for known terms or spelled letters.
                if (piece.value.length > 9) break
            }
            if (replacement == null && letter.containsMatchIn(part.value) && hindi.containsMatchIn(part.value)) {
                replacement = latinEdge.split(part.value).joinToString(" ") { lookup(it) ?: it }
            }
            val from = part.range.first
            val to = pieces[end].range.last + 1
            terms += Term(from, to, line.substring(from, to), replacement)
            index = end + 1
        }
        return terms
    }

    private fun horizontalSpace(line: String, start: Int, end: Int) =
        (start until end).all { line[it] == ' ' || line[it] == '\t' }

    private data class Spellings(val mixed: String, val english: String, val hindiProse: Boolean)

    private fun spellings(line: String, continuation: Boolean): Spellings {
        if (!hindi.containsMatchIn(line)) return Spellings(line, line, false)
        val terms = parse(line)
        val prose = (terms.size >= 12 || continuation) &&
            terms.count { it.english == null && hindi.containsMatchIn(it.original) } * 2 >= terms.size
        val explaining = prose && terms.any { it.original == "कैसे" } &&
            terms.any { it.english in instruction && it.english != "tutorial" }
        val result = StringBuilder()
        val expanded = StringBuilder()
        var pos = 0
        for ((i, term) in terms.withIndex()) {
            fun nearby(offset: Int): String? {
                val other = terms.getOrNull(i + offset) ?: return null
                for (j in minOf(i, i + offset) until maxOf(i, i + offset)) {
                    if (!horizontalSpace(line, terms[j].end, terms[j + 1].start)) return null
                    if (j != i && terms[j].original in separate) return null
                }
                return other.english ?: other.original
            }
            val english = term.english ?: contextual(term.original, ::nearby)
            // Common loanwords in a Hindi explanation often use Devanagari.
            // Keep technical identifiers, abbreviations and existing Latin text.
            val keep = prose && !letter.containsMatchIn(term.original) && (
                english in common || (explaining && english in instruction) ||
                (english == "LibreOffice" && nearby(1) == "suite") ||
                (english == "version" && nearby(-1) == "suite") ||
                (english == "bank" && nearby(-1) == "में") ||
                // Hindi glosses often repeat a term phonetically before its meaning.
                (english in banking && (1..3).any { nearby(it) in gloss })
            )
            result.append(line, pos, term.start)
            result.append(if (keep || english == null) term.original else english)
            expanded.append(line, pos, term.start).append(english ?: term.original)
            pos = term.end
        }
        return Spellings(result.append(line, pos, line.length).toString(),
            expanded.append(line, pos, line.length).toString(), prose)
    }

    fun render(line: String): String = spellings(line, false).mixed

    fun format(draft: SpeechDraft): SpeechDraft {
        // Carry only the writing style through a short pause. No term
        // matching or context lookup crosses a timestamped span.
        var prose = false
        val lines = draft.spans.mapIndexed { i, span ->
            spellings(span.text, prose && i !in draft.gaps).also { prose = it.hindiProse }
        }
        val text = lines.joinToString("\n") { it.mixed }
        if (text.length > TextScamChecker.MAX_CHARS) return draft
        val masked = MediaText.mask(text).split('\n')
        val expanded = lines.joinToString("\n") { it.english }
        val full = if (expanded == text || expanded.length > TextScamChecker.MAX_CHARS) null
            else MediaText.mask(expanded).split('\n')
        return draft.copy(spans = draft.spans.mapIndexed { i, span ->
            val original = span.text.takeUnless { it == masked[i] }
            val english = full?.get(i)?.takeUnless { it == masked[i] || it == span.text }
            span.copy(text = masked[i], original = original, english = english)
        })
    }
}
