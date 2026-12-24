/*
 * CyberSentinel: downloads the scam-news feed and keeps the last result per language, so the
 * Tips tab still shows news offline. Re-downloads when the saved copy is older than 3 hours.
 */

package com.example.scamcallmonitor.news

import android.content.Context
import com.example.scamcallmonitor.alerts.AlertLanguage
import com.example.scamcallmonitor.utils.AppLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class NewsResult(
    val items: List<NewsItem>,
    val fromCache: Boolean,
    val failed: Boolean
)

object ScamNewsRepository {
    private const val PREFS = "cybersentinel_news"
    private const val MAX_AGE_MS = 3L * 60 * 60 * 1000
    private const val TIMEOUT_MS = 8000

    suspend fun load(context: Context, lang: AlertLanguage, force: Boolean = false): NewsResult = withContext(Dispatchers.IO) {
        val cached = readCache(context, lang)
        val fresh = cached != null && System.currentTimeMillis() - cached.first < MAX_AGE_MS
        if (!force && fresh) return@withContext NewsResult(cached!!.second, fromCache = false, failed = false)

        try {
            val xml = download(ScamNewsFeed.feedUrl(lang))
            val items = ScamNewsFeed.latest(ScamNewsFeed.parse(xml))
            if (items.isNotEmpty()) writeCache(context, lang, items)
            NewsResult(items.ifEmpty { cached?.second.orEmpty() }, fromCache = items.isEmpty() && cached != null, failed = false)
        } catch (e: Exception) {
            AppLogger.w("SCAM_NEWS", "News download failed: ${e.message}")
            NewsResult(cached?.second.orEmpty(), fromCache = cached != null, failed = true)
        }
    }

    private fun download(url: String): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            setRequestProperty("User-Agent", "CyberSentinel/1.0 (Android)")
        }
        try {
            if (conn.responseCode !in 200..299) error("HTTP ${conn.responseCode}")
            return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun readCache(context: Context, lang: AlertLanguage): Pair<Long, List<NewsItem>>? = try {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString("items_${lang.code}", null) ?: return null
        val arr = JSONArray(raw)
        val items = List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            NewsItem(o.getString("t"), o.optString("s"), o.getString("l"), o.optLong("p"))
        }
        prefs.getLong("at_${lang.code}", 0L) to items
    } catch (e: Exception) {
        null
    }

    private fun writeCache(context: Context, lang: AlertLanguage, items: List<NewsItem>) {
        val arr = JSONArray()
        items.forEach { arr.put(JSONObject().put("t", it.title).put("s", it.source).put("l", it.link).put("p", it.publishedMs)) }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("items_${lang.code}", arr.toString())
            .putLong("at_${lang.code}", System.currentTimeMillis())
            .apply()
    }
}
