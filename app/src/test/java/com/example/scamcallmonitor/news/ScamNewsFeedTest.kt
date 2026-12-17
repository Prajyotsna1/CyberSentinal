package com.example.scamcallmonitor.news

import com.example.scamcallmonitor.alerts.AlertLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScamNewsFeedTest {

    // Same structure as Google News RSS (synthetic headlines).
    private val rss = """<?xml version="1.0" encoding="UTF-8"?>
<rss version="2.0"><channel><title>test</title>
<item><title>Woman loses Rs 12 lakh in digital arrest scam in Pune - City Times</title>
  <link>https://news.google.com/rss/articles/AAA</link><pubDate>Mon, 30 Nov 2026 08:18:10 GMT</pubDate>
  <source url="https://citytimes.example">City Times</source></item>
<item><title>Pune woman loses Rs 12 lakh to digital arrest scam - Daily Herald</title>
  <link>https://news.google.com/rss/articles/BBB</link><pubDate>Mon, 30 Nov 2026 09:00:00 GMT</pubDate>
  <source url="https://herald.example">Daily Herald</source></item>
<item><title>Police warn of fake courier OTP calls - Metro News</title>
  <link>https://news.google.com/rss/articles/CCC</link><pubDate>Tue, 01 Dec 2026 06:00:00 GMT</pubDate>
  <source url="https://metro.example">Metro News</source></item>
<item><title>Bad link item - Nowhere</title><link>javascript:alert(1)</link>
  <pubDate>Tue, 01 Dec 2026 07:00:00 GMT</pubDate><source url="x">Nowhere</source></item>
</channel></rss>"""

    @Test
    fun parse_cleansTitles_andDropsNonHttpsLinks() {
        val items = ScamNewsFeed.parse(rss)
        assertEquals(3, items.size)
        assertEquals("Woman loses Rs 12 lakh in digital arrest scam in Pune", items[0].title)
        assertEquals("City Times", items[0].source)
        assertTrue(items.all { it.link.startsWith("https://") })
    }

    @Test
    fun latest_isNewestFirst_andDropsSameStoryFromAnotherOutlet() {
        val latest = ScamNewsFeed.latest(ScamNewsFeed.parse(rss))
        assertEquals(listOf("Police warn of fake courier OTP calls", "Pune woman loses Rs 12 lakh to digital arrest scam"),
            latest.map { it.title })
    }

    @Test
    fun doctype_isRefused() {
        val evil = """<?xml version="1.0"?><!DOCTYPE r [<!ENTITY x "boom">]><rss><channel><item>
            <title>&x;</title><link>https://a</link></item></channel></rss>"""
        assertTrue(ScamNewsFeed.parse(evil).isEmpty())
    }

    @Test
    fun urls_areEncodedPerLanguage() {
        assertTrue(ScamNewsFeed.feedUrl(AlertLanguage.HINDI).contains("ceid=IN:hi"))
        assertTrue(ScamNewsFeed.feedUrl(AlertLanguage.ENGLISH).startsWith("https://news.google.com/rss/search?q="))
        assertEquals("https://www.google.com/search?q=digital+arrest+%26+OTP", ScamNewsFeed.googleSearchUrl("digital arrest & OTP"))
    }
}
