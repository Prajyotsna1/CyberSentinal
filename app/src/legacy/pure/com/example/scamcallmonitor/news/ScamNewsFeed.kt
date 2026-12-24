/*
 * CyberSentinel: latest scam / cyber-fraud news for India (Tips tab).
 *
 * Source: Google News' public RSS search feed - a stable, structured feed rather than scraping
 * news sites' HTML (which breaks whenever a site changes its layout). The query is in the app's
 * language (English / Hindi / Marathi) and limited to the last 7 days.
 *
 * Pure Kotlin + javax.xml so parsing, cleaning and de-duplication are unit-tested on the JVM.
 * Feed content is untrusted: we only keep plain text and https links; DTDs are refused.
 */

package com.example.scamcallmonitor.news

import com.example.scamcallmonitor.alerts.AlertLanguage
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.net.URLEncoder
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import javax.xml.parsers.DocumentBuilderFactory

data class NewsItem(
    val title: String,
    val source: String,
    val link: String,
    val publishedMs: Long
)

object ScamNewsFeed {

    private const val BASE = "https://news.google.com/rss/search?q="

    fun feedUrl(lang: AlertLanguage): String {
        val (query, locale) = when (lang) {
            AlertLanguage.ENGLISH, AlertLanguage.HINGLISH ->
                "(cyber fraud OR scam OR \"digital arrest\" OR \"OTP fraud\") India when:7d" to "hl=en-IN&gl=IN&ceid=IN:en"
            AlertLanguage.HINDI ->
                "(साइबर ठगी OR साइबर धोखाधड़ी OR \"डिजिटल अरेस्ट\") when:7d" to "hl=hi&gl=IN&ceid=IN:hi"
            AlertLanguage.MARATHI ->
                "(सायबर फसवणूक OR \"डिजिटल अरेस्ट\" OR ऑनलाइन फसवणूक) when:7d" to "hl=mr&gl=IN&ceid=IN:mr"
        }
        return BASE + URLEncoder.encode(query, "UTF-8") + "&" + locale
    }

    /** A Google web search pre-filled with [text] (the arrow button on each story). */
    fun googleSearchUrl(text: String): String =
        "https://www.google.com/search?q=" + URLEncoder.encode(text, "UTF-8")

    /** Google News search page (not RSS) for "More on Google News". */
    fun moreNewsUrl(lang: AlertLanguage): String = feedUrl(lang).replace("/rss/search", "/search")

    fun parse(xml: String): List<NewsItem> {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isExpandEntityReferences = false
            isNamespaceAware = false
            // Untrusted input: refuse DOCTYPE (XXE / entity expansion). Not every parser knows
            // the feature name, hence the guard.
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        }
        if (xml.contains("<!DOCTYPE", ignoreCase = true)) return emptyList()
        val doc = factory.newDocumentBuilder().parse(ByteArrayInputStream(xml.toByteArray(Charsets.UTF_8)))
        val nodes = doc.getElementsByTagName("item")
        val out = ArrayList<NewsItem>(nodes.length)
        for (i in 0 until nodes.length) {
            val item = nodes.item(i) as? Element ?: continue
            val rawTitle = item.text("title")
            val source = item.text("source")
            val link = item.text("link")
            if (rawTitle.isBlank() || !link.startsWith("https://")) continue
            out += NewsItem(
                title = cleanTitle(rawTitle, source),
                source = source,
                link = link,
                publishedMs = parseDate(item.text("pubDate"))
            )
        }
        return out
    }

    /** Newest first, near-duplicates (same story from several outlets) removed, capped at [limit]. */
    fun latest(items: List<NewsItem>, limit: Int = 8): List<NewsItem> {
        val kept = ArrayList<NewsItem>()
        for (item in items.sortedByDescending { it.publishedMs }) {
            val words = significantWords(item.title)
            if (kept.none { similarity(words, significantWords(it.title)) >= 0.5 }) kept += item
            if (kept.size == limit) break
        }
        return kept
    }

    /** Google News titles end with " - Outlet"; the outlet is shown separately. */
    fun cleanTitle(title: String, source: String): String {
        val t = title.trim()
        if (source.isNotBlank() && t.endsWith(" - $source")) return t.removeSuffix(" - $source").trim()
        return t
    }

    private fun Element.text(tag: String): String =
        getElementsByTagName(tag).item(0)?.textContent?.trim().orEmpty()

    private fun parseDate(value: String): Long =
        runCatching { ZonedDateTime.parse(value, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli() }
            .getOrDefault(0L)

    private fun significantWords(title: String): Set<String> =
        title.lowercase().split(Regex("[^\\p{L}\\p{N}\\p{M}]+")).filter { it.length > 3 }.toSet()

    private fun similarity(a: Set<String>, b: Set<String>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        return a.intersect(b).size.toDouble() / a.union(b).size
    }
}
