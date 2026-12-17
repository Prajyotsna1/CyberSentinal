/*
 * CyberSentinel: History (threat log).
 *
 * Summary strip -> search -> date / type filters -> incidents grouped by day in a 2-column grid of
 * folder cards. Swipe a card left to delete (with Undo); tap it for the detail screen, which has the
 * full explanation and the actions: call 1930, share a ready-made complaint, report online, block.
 */

@file:OptIn(ExperimentalLayoutApi::class)

package com.example.scamcallmonitor.ui.history

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.BlockedNumberContract
import android.telecom.TelecomManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.scamcallmonitor.RedFlagChip
import com.example.scamcallmonitor.history.DateRange
import com.example.scamcallmonitor.history.IncidentCategory
import com.example.scamcallmonitor.history.IncidentFilters
import com.example.scamcallmonitor.history.IncidentInsights
import com.example.scamcallmonitor.history.ScamHistoryRepository
import com.example.scamcallmonitor.history.ScamIncident
import com.example.scamcallmonitor.ui.AppLanguageState
import com.example.scamcallmonitor.ui.AppStrings
import com.example.scamcallmonitor.ui.CsColors
import com.example.scamcallmonitor.ui.HistoryFilterBar
import com.example.scamcallmonitor.ui.LocalStrings
import com.example.scamcallmonitor.ui.label
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun HistoryScreen(context: Context) {
    val s = LocalStrings.current
    val language by AppLanguageState.language.collectAsState()
    val locale = language.locale

    var incidents by remember { mutableStateOf(ScamHistoryRepository.getAll(context)) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var filterCategory by rememberSaveable { mutableStateOf<IncidentCategory?>(null) }
    var filterRange by rememberSaveable { mutableStateOf(DateRange.ALL) }
    var query by rememberSaveable { mutableStateOf("") }
    var lastDeleted by remember { mutableStateOf<ScamIncident?>(null) }

    val visible = remember(incidents, filterCategory, filterRange, query) {
        IncidentFilters.apply(incidents, filterCategory, filterRange).filter { IncidentInsights.matchesSearch(it, query) }
    }
    val repeats = remember(incidents) { IncidentInsights.repeatCounts(incidents) }

    fun delete(incident: ScamIncident) {
        ScamHistoryRepository.delete(context, incident.id)
        incidents = ScamHistoryRepository.getAll(context)
        lastDeleted = incident
        if (selectedId == incident.id) selectedId = null
    }

    LaunchedEffect(lastDeleted) {
        if (lastDeleted != null) {
            delay(6000)
            lastDeleted = null
        }
    }

    val selected = incidents.firstOrNull { it.id == selectedId }
    if (selected != null) {
        BackHandler { selectedId = null }
        IncidentDetail(
            incident = selected,
            repeatCount = IncidentInsights.callerKey(selected.phoneNumber)?.let { repeats[it] } ?: 1,
            locale = locale,
            onBack = { selectedId = null },
            onDelete = { delete(selected) }
        )
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // --- Header ---
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(s.historyTitle, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = CsColors.TextPrimary)
                Text(s.historyCount(incidents.size), fontSize = 13.sp, color = CsColors.TextSecondary)
            }
            if (incidents.isNotEmpty()) {
                TextButton(onClick = {
                    ScamHistoryRepository.clear(context)
                    incidents = emptyList()
                    filterCategory = null; filterRange = DateRange.ALL; query = ""
                }) {
                    Icon(Icons.Outlined.DeleteSweep, contentDescription = null, tint = CsColors.Danger, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(s.clearAll, color = CsColors.Danger, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        lastDeleted?.let { deleted ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(CsColors.SurfaceRaised)
                    .padding(start = 14.dp, end = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(s.deletedMsg, color = CsColors.TextPrimary, fontSize = 14.sp)
                TextButton(onClick = {
                    ScamHistoryRepository.save(context, deleted)
                    incidents = ScamHistoryRepository.getAll(context)
                    lastDeleted = null
                }) { Text(s.undo, color = CsColors.Accent, fontWeight = FontWeight.Bold) }
            }
        }

        if (incidents.isEmpty()) {
            EmptyHistory(s) { incidents = ScamHistoryRepository.seedDefaultsIfEmpty(context) }
            return@Column
        }

        SummaryStrip(incidents, s)

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            placeholder = { Text(s.searchHint, color = CsColors.TextMuted) },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = CsColors.TextSecondary) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(Icons.Outlined.Close, contentDescription = s.clearFilters, tint = CsColors.TextSecondary)
                    }
                }
            }
        )

        HistoryFilterBar(
            all = incidents,
            category = filterCategory,
            range = filterRange,
            shownCount = visible.size,
            onCategory = { filterCategory = it },
            onRange = { filterRange = it },
            onClear = { filterCategory = null; filterRange = DateRange.ALL }
        )

        if (visible.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(s.noMatches, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = CsColors.TextPrimary)
                TextButton(onClick = { filterCategory = null; filterRange = DateRange.ALL; query = "" }) {
                    Text(s.clearFilters, color = CsColors.Accent, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // --- Grouped 2-column grid ---
        val today = LocalDate.now()
        val dayFormat = remember(locale) { DateTimeFormatter.ofPattern("d MMM yyyy", locale) }
        IncidentInsights.groupByDay(visible).forEach { (day, items) ->
            Text(
                text = when (day) {
                    today -> s.dayToday
                    today.minusDays(1) -> s.dayYesterday
                    else -> day.format(dayFormat)
                },
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = CsColors.TextSecondary,
                modifier = Modifier.padding(top = 4.dp)
            )
            items.chunked(2).forEach { row ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { incident ->
                        key(incident.id) {
                            Box(modifier = Modifier.weight(1f)) {
                                SwipeToDelete(onDelete = { delete(incident) }) {
                                    IncidentFolderCard(
                                        incident = incident,
                                        repeatCount = IncidentInsights.callerKey(incident.phoneNumber)?.let { repeats[it] } ?: 1,
                                        locale = locale,
                                        onClick = { selectedId = incident.id }
                                    )
                                }
                            }
                        }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun SummaryStrip(incidents: List<ScamIncident>, s: AppStrings) {
    val summary = remember(incidents) { IncidentInsights.summary(incidents) }
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        StatTile(summary.total.toString(), s.statCaught, CsColors.Accent, Modifier.weight(1f))
        StatTile(summary.lastSevenDays.toString(), s.statThisWeek, CsColors.TextPrimary, Modifier.weight(1f))
        val top = summary.mostCommon
        StatTile(
            value = top?.let { s.label(it) } ?: "—",
            label = s.statTopType,
            valueColor = top?.hue() ?: CsColors.TextPrimary,
            modifier = Modifier.weight(1f),
            compact = true
        )
    }
}

@Composable
private fun StatTile(value: String, label: String, valueColor: androidx.compose.ui.graphics.Color, modifier: Modifier, compact: Boolean = false) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(CsColors.Surface)
            .border(1.dp, CsColors.Outline, RoundedCornerShape(16.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = value,
            fontSize = if (compact) 15.sp else 24.sp,
            lineHeight = if (compact) 19.sp else 28.sp,
            fontWeight = FontWeight.Bold,
            color = valueColor,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(label, fontSize = 12.sp, color = CsColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun IncidentFolderCard(incident: ScamIncident, repeatCount: Int, locale: Locale, onClick: () -> Unit) {
    val s = LocalStrings.current
    val category = IncidentCategory.of(incident.scamType)
    val hue = category.hue()
    val time = remember(incident.timestampMs, locale) {
        Instant.ofEpochMilli(incident.timestampMs).atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("h:mm a", locale))
    }
    FolderSurface(
        hue = hue,
        tabLabel = s.label(category),
        modifier = Modifier.fillMaxWidth().clickable(onClickLabel = s.detailTitle, onClick = onClick)
    ) {
        Text(time, fontSize = 12.sp, color = CsColors.TextSecondary)
        Spacer(Modifier.height(6.dp))
        Text(
            text = incident.phoneNumber,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = CsColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = incident.scamType,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            color = CsColors.TextSecondary,
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(10.dp))
        RiskBar(incident.scamScore, hue, s.risk.replaceFirstChar { it.uppercase() })
        Spacer(Modifier.height(10.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Pill(incident.durationFormatted)
            if (repeatCount > 1) Pill(s.calledTimes(repeatCount), color = hue, background = hue.copy(alpha = 0.15f))
        }
    }
}

@Composable
private fun EmptyHistory(s: AppStrings, onLoadSamples: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(CsColors.Surface)
            .border(1.dp, CsColors.Outline, RoundedCornerShape(18.dp))
            .padding(vertical = 28.dp, horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(Icons.Outlined.Shield, contentDescription = null, tint = CsColors.TextSecondary, modifier = Modifier.size(36.dp))
        Text(s.historyEmptyTitle, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = CsColors.TextPrimary)
        Text(s.historyEmptyBody, fontSize = 14.sp, lineHeight = 19.sp, color = CsColors.TextSecondary)
        TextButton(onClick = onLoadSamples) { Text(s.loadSamples, color = CsColors.Accent, fontWeight = FontWeight.SemiBold) }
    }
}

// ---------------------------------------------------------------------------------------------
// Detail screen
// ---------------------------------------------------------------------------------------------

@Composable
private fun IncidentDetail(
    incident: ScamIncident,
    repeatCount: Int,
    locale: Locale,
    onBack: () -> Unit,
    onDelete: () -> Unit
) {
    val s = LocalStrings.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val category = IncidentCategory.of(incident.scamType)
    val hue = category.hue()
    val whenText = remember(incident.timestampMs, locale) {
        Instant.ofEpochMilli(incident.timestampMs).atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a", locale))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = s.back, tint = CsColors.TextPrimary)
            }
            Text(s.detailTitle, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = CsColors.TextPrimary)
        }

        FolderSurface(hue = hue, tabLabel = s.label(category), modifier = Modifier.fillMaxWidth(), glowStrength = 0.42f) {
            Text(incident.phoneNumber, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = CsColors.TextPrimary)
            Text(incident.scamType, fontSize = 15.sp, lineHeight = 20.sp, color = CsColors.TextSecondary)
            Spacer(Modifier.height(10.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Pill(whenText)
                Pill("${s.duration} ${incident.durationFormatted}")
                if (repeatCount > 1) Pill(s.calledTimes(repeatCount), color = hue, background = hue.copy(alpha = 0.15f))
            }
            Spacer(Modifier.height(12.dp))
            RiskBar(incident.scamScore, hue, s.risk.replaceFirstChar { it.uppercase() })
        }

        if (incident.explanation.isNotBlank()) DetailSection(s.whyLabel) {
            Text(incident.explanation, fontSize = 15.sp, lineHeight = 21.sp, color = CsColors.TextPrimary)
        }
        if (incident.tacticsUsed.isNotEmpty()) DetailSection(s.signsLabel) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                incident.tacticsUsed.forEach { RedFlagChip(text = s.det.sign(it), color = hue) }
            }
        }
        if (incident.timeline.isNotEmpty()) DetailSection(title = null) {
            com.example.scamcallmonitor.ui.ScamTimelineSection(
                events = incident.timeline,
                scamType = incident.scamType,
                isScam = incident.scamScore >= 50
            )
        }
        if (incident.transcriptSnippet.isNotBlank()) DetailSection(s.whatCallerSaid) {
            Text("“${incident.transcriptSnippet}”", fontSize = 15.sp, lineHeight = 21.sp, color = CsColors.TextPrimary)
        }

        Text(s.actionsTitle, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = CsColors.TextSecondary)
        Button(
            onClick = { launch(context) { Intent(Intent.ACTION_DIAL, Uri.parse("tel:1930")) } },
            modifier = Modifier.fillMaxWidth().height(54.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = CsColors.Accent, contentColor = CsColors.OnAccent)
        ) { ActionLabel(Icons.Outlined.Call, s.reportCall1930) }
        ActionButton(Icons.Outlined.Share, s.shareReport) {
            launch(context) {
                Intent.createChooser(
                    Intent(Intent.ACTION_SEND)
                        .setType("text/plain")
                        .putExtra(Intent.EXTRA_SUBJECT, "Cyber fraud call report")
                        .putExtra(Intent.EXTRA_TEXT, IncidentInsights.reportText(incident)),
                    s.shareReport
                )
            }
        }
        ActionButton(Icons.Outlined.Language, s.reportOnline) {
            launch(context) { Intent(Intent.ACTION_VIEW, Uri.parse("https://cybercrime.gov.in")) }
        }
        if (IncidentInsights.callerKey(incident.phoneNumber) != null) {
            ActionButton(Icons.Outlined.Block, s.blockNumber) { blockNumber(context, incident.phoneNumber, s) }
        }
        TextButton(onClick = onDelete, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Outlined.Delete, contentDescription = null, tint = CsColors.Danger, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(s.delete, color = CsColors.Danger, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun DetailSection(title: String?, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(CsColors.Surface)
            .border(1.dp, CsColors.Outline, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (title != null) Text(title, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = CsColors.TextSecondary)
        content()
    }
}

@Composable
private fun ActionButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(52.dp),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, CsColors.Outline),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = CsColors.TextPrimary)
    ) { ActionLabel(icon, label) }
}

@Composable
private fun ActionLabel(icon: ImageVector, label: String) {
    Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
    Spacer(Modifier.width(10.dp))
    Text(label, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
}

private fun launch(context: Context, intent: () -> Intent) {
    try {
        context.startActivity(intent())
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, e.message ?: "No app can open this", Toast.LENGTH_SHORT).show()
    }
}

/**
 * Only the default phone/SMS app may write to Android's block list. If CyberSentinel can, the
 * number is blocked directly; otherwise it is copied and the system block-list screen is opened.
 */
private fun blockNumber(context: Context, number: String, s: AppStrings) {
    val blocked = try {
        BlockedNumberContract.canCurrentUserBlockNumbers(context) &&
            context.contentResolver.insert(
                BlockedNumberContract.BlockedNumbers.CONTENT_URI,
                ContentValues().apply { put(BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER, number) }
            ) != null
    } catch (e: SecurityException) {
        false
    } catch (e: Exception) {
        false
    }
    if (blocked) {
        Toast.makeText(context, s.blockedDone, Toast.LENGTH_SHORT).show()
        return
    }
    context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("number", number))
    Toast.makeText(context, s.blockCopied, Toast.LENGTH_LONG).show()
    try {
        context.getSystemService(TelecomManager::class.java)?.createManageBlockedNumbersIntent()?.let { context.startActivity(it) }
    } catch (e: Exception) {
        // Some phones hide the block-list screen; the copied number is still useful.
    }
}
