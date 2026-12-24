/*
 * CyberSentinel: "Latest scam news" on the Tips tab.
 * Tap a story to open the article; the arrow opens a Google search pre-filled with the headline.
 */

package com.example.scamcallmonitor.ui.awareness

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.scamcallmonitor.news.NewsItem
import com.example.scamcallmonitor.news.NewsResult
import com.example.scamcallmonitor.news.ScamNewsFeed
import com.example.scamcallmonitor.news.ScamNewsRepository
import com.example.scamcallmonitor.ui.AppLanguageState
import com.example.scamcallmonitor.ui.AppStrings
import com.example.scamcallmonitor.ui.CsColors
import com.example.scamcallmonitor.ui.LocalStrings

@Composable
fun LatestNewsSection() {
    val s = LocalStrings.current
    val context = LocalContext.current
    val language by AppLanguageState.language.collectAsState()
    var result by remember(language) { mutableStateOf<NewsResult?>(null) }
    var loading by remember(language) { mutableStateOf(true) }
    var forceReload by remember { mutableIntStateOf(0) }

    LaunchedEffect(language, forceReload) {
        loading = true
        result = ScamNewsRepository.load(context, language, force = forceReload > 0)
        loading = false
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                s.latestNews,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.5.sp,
                color = CsColors.TextSecondary,
                modifier = Modifier.weight(1f).padding(start = 4.dp)
            )
            if (loading) {
                CircularProgressIndicator(modifier = Modifier.padding(12.dp).size(18.dp), strokeWidth = 2.dp, color = CsColors.Accent)
            } else {
                IconButton(onClick = { forceReload++ }) {
                    Icon(Icons.Outlined.Refresh, contentDescription = s.refresh, tint = CsColors.TextSecondary)
                }
            }
        }

        val current = result
        val items = current?.items.orEmpty()
        when {
            current == null -> Text(s.newsLoading, fontSize = 14.sp, color = CsColors.TextSecondary, modifier = Modifier.padding(start = 4.dp))
            items.isEmpty() && current.failed -> Text(s.newsError, fontSize = 14.sp, color = CsColors.Warn, modifier = Modifier.padding(start = 4.dp))
            items.isEmpty() -> Text(s.newsEmpty, fontSize = 14.sp, color = CsColors.TextSecondary, modifier = Modifier.padding(start = 4.dp))
            else -> {
                if (current.failed && current.fromCache) {
                    Text(s.newsOffline, fontSize = 13.sp, color = CsColors.Warn, modifier = Modifier.padding(start = 4.dp))
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(CsColors.Surface)
                        .border(1.dp, CsColors.Outline, RoundedCornerShape(18.dp))
                ) {
                    items.forEachIndexed { i, item ->
                        if (i > 0) Box(Modifier.padding(horizontal = 14.dp).fillMaxWidth().height(1.dp).background(CsColors.Divider))
                        NewsRow(item, s, context)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(s.newsSourceNote, fontSize = 12.sp, color = CsColors.TextMuted, modifier = Modifier.weight(1f).padding(start = 4.dp))
                    TextButton(onClick = { open(context, ScamNewsFeed.moreNewsUrl(language)) }) {
                        Text(s.moreNews, color = CsColors.Accent, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun NewsRow(item: NewsItem, s: AppStrings, context: Context) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = item.source) { open(context, item.link) }
            .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                item.title,
                fontSize = 15.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = CsColors.TextPrimary,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            val meta = listOf(item.source, ago(item.publishedMs, s)).filter { it.isNotBlank() }.joinToString(" · ")
            Text(meta, fontSize = 12.sp, color = CsColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(4.dp))
        IconButton(onClick = { open(context, ScamNewsFeed.googleSearchUrl(item.title)) }) {
            Box(
                modifier = Modifier.size(36.dp).clip(CircleShape).background(CsColors.AccentContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.AutoMirrored.Outlined.ArrowForward,
                    contentDescription = s.searchOnGoogle,
                    tint = CsColors.Accent,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

private fun ago(publishedMs: Long, s: AppStrings): String {
    if (publishedMs <= 0) return ""
    val minutes = ((System.currentTimeMillis() - publishedMs) / 60_000).coerceAtLeast(1)
    return when {
        minutes < 60 -> s.minutesAgo(minutes)
        minutes < 24 * 60 -> s.hoursAgo(minutes / 60)
        else -> s.daysAgo(minutes / (24 * 60))
    }
}

private fun open(context: Context, url: String) {
    if (!url.startsWith("https://")) return
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, e.message ?: "No browser found", Toast.LENGTH_SHORT).show()
    }
}
