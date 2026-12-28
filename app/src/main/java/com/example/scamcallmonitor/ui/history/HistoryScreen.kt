package com.example.scamcallmonitor.ui.history

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.CompareArrows
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import com.example.scamcallmonitor.detection.check.Kind
import com.example.scamcallmonitor.detection.check.Level
import com.example.scamcallmonitor.detection.check.Source
import com.example.scamcallmonitor.history.*
import com.example.scamcallmonitor.ui.*
import com.example.scamcallmonitor.ui.suiss.*
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.launch

internal fun date(at: Long): String = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault())
    .format(DateTimeFormatter.ofPattern("d MMM yyyy · HH:mm", AppLanguageState.language.value.locale))

internal fun AppStrings.level(row: CheckSummary) = when (row.interpretation.level) {
    Level.DANGER -> check.danger
    Level.CAUTION -> check.caution
    Level.NO_CLEAR_WARNING -> if (row.hasPayment) payment.title else checkVerdictSafe
    Level.UNABLE -> check.unable
}

@Composable
internal fun SummaryCard(row: CheckSummary, onOpen: () -> Unit) {
    SummaryPanel(row, onOpen)
}

@Composable
private fun SummaryPanel(row: CheckSummary, onOpen: () -> Unit, onDelete: (() -> Unit)? = null) {
    val s = LocalStrings.current
    val copy = remember(s) { SummaryStrings(s) }
    val level = remember(row) { row.interpretation.level }
    val accent = when (level) {
        Level.DANGER -> CsColors.Danger
        Level.CAUTION -> CsColors.Warn
        else -> CsColors.Accent
    }
    val icon = when (row.readings.first().source) {
        Source.QR -> Icons.Outlined.QrCodeScanner
        Source.OCR -> Icons.Outlined.Image
        Source.RECORDING -> Icons.Outlined.GraphicEq
        Source.IMPORTED -> Icons.Outlined.BookmarkBorder
        else -> if (row.hasPayment) Icons.Outlined.Payments else Icons.Outlined.ChatBubbleOutline
    }
    Column(Modifier.fillMaxWidth().glassPanel(accent)) {
        Column(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOpen)
            .padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                IconTile(icon, accent)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    val title = copy.label(row.readings.first().kind)
                    val source = row.readings.distinctBy { it.item }.joinToString(" + ") { copy.origin(it) }
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    if (source != title) Text(source, style = MaterialTheme.typography.bodyMedium, color = CsColors.TextSecondary)
                    Text(date(row.savedAt), color = CsColors.TextMuted, style = MaterialTheme.typography.bodySmall)
                }
                Icon(Icons.Outlined.ChevronRight, null, tint = CsColors.TextMuted)
            }
            Row(Modifier.fillMaxWidth().background(accent.copy(alpha = .08f), RoundedCornerShape(16.dp))
                .padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(when (level) {
                    Level.DANGER -> Icons.Outlined.GppBad
                    Level.CAUTION -> Icons.Outlined.WarningAmber
                    else -> Icons.Outlined.Info
                }, null, Modifier.size(18.dp), tint = accent)
                Text(copy.estimate + " · " + s.level(row), color = accent,
                    style = MaterialTheme.typography.labelLarge)
            }
        }
        if (onDelete != null) {
            HorizontalDivider(Modifier.padding(horizontal = 16.dp))
            FlowRow(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = onOpen, modifier = Modifier.historyAction(s.change, row.savedAt)) {
                    Icon(Icons.Outlined.Edit, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(s.change)
                }
                TextButton(onClick = onDelete, modifier = Modifier.historyAction(s.delete, row.savedAt),
                    colors = ButtonDefaults.textButtonColors(contentColor = CsColors.Danger)) {
                    Icon(Icons.Outlined.DeleteOutline, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(s.delete)
                }
            }
        }
    }
}

@Composable
private fun EmptyHistory(copy: SummaryStrings, onNewCheck: (() -> Unit)?, hasLegacy: Boolean) {
    val s = LocalStrings.current
    Empty(Modifier.glassPanel()) {
        EmptyHeader {
            if (!hasLegacy) EmptyMedia { VaultArtwork() }
            EmptyTitle(copy.empty)
            if (!hasLegacy) EmptyDescription(s.localized(
                "After a check, open “${copy.review}” and choose what to keep.",
                "जाँच के बाद “${copy.review}” खोलें और चुनें कि क्या सहेजना है।",
                "तपासणीनंतर “${copy.review}” उघडा आणि काय जतन करायचे ते निवडा.",
                "Check ke baad “${copy.review}” kholein aur chunein ki kya save karna hai."))
        }
        if (onNewCheck != null) EmptyContent {
            GlowButton(s.payment.newCheck, onNewCheck, icon = Icons.Outlined.Add)
        }
    }
    PrivacyNote(copy.privacy)
}

@Composable
private fun PrivacyNote(note: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(Icons.Outlined.Lock, null, Modifier.size(18.dp), tint = CsColors.TextSecondary)
        Text(note, color = CsColors.TextSecondary, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
internal fun Include(label: String, selected: Boolean, change: (Boolean) -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Row(Modifier.fillMaxWidth().clip(shape)
        .background(if (selected) CsColors.AccentContainer else CsColors.Surface)
        .border(1.dp, if (selected) CsColors.Accent.copy(alpha = .55f) else CsColors.Divider, shape)
        .toggleable(selected, role = Role.Checkbox, onValueChange = change)
        .heightIn(min = 52.dp).padding(12.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Checkbox(selected, onCheckedChange = null)
        Text(label, Modifier.weight(1f))
    }
}

@Composable
internal fun ReviewSummary(
    draft: CheckSummary, amount: Long?, close: () -> Unit,
    save: suspend (CheckSummary) -> Boolean
) {
    val s = LocalStrings.current
    val copy = remember(s) { SummaryStrings(s) }
    var selected by remember(draft) { mutableStateOf(draft.readings.toSet()) }
    var intent by remember(draft) { mutableStateOf(draft.expectation) }
    var confirmed by remember(draft) { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var preview by remember(draft) { mutableStateOf<CheckSummary?>(null) }
    val reviewed = if (selected.isEmpty()) null else draft.reviewed(selected, intent, amount.takeIf { confirmed })
    Dialog(onDismissRequest = { if (preview != null) preview = null else if (!saving) close() }, properties = DialogProperties(
        usePlatformDefaultWidth = false, securePolicy = SecureFlagPolicy.SecureOn)) {
        Box(Modifier.fillMaxSize().sentinelBackdrop()) {
            val report = preview
            if (report != null) {
                ReportPreview(report, edit = { preview = null }, cancel = close)
            } else Column(Modifier.safeDrawingPadding().padding(horizontal = 18.dp)) {
                Text(copy.review, Modifier.padding(vertical = 14.dp).semantics { heading(); paneTitle = copy.review },
                    style = MaterialTheme.typography.headlineSmall)
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PrivacyNote(copy.privacy)
                    SectionTitle(copy.readings, Icons.Outlined.Checklist)
                    if (draft.savedAt > 0) {
                        Text(s.localized("Expires", "समाप्ति", "मुदत संपते", "Expiry") + " · " + date(draft.expiresAt),
                            style = MaterialTheme.typography.bodySmall, color = CsColors.TextSecondary)
                    }
                    draft.readings.forEach { row ->
                        val first = if (row == reviewed?.readings?.firstOrNull()) copy.first + " · " else ""
                        Include(first + copy.origin(row) + " " + row.item + "\n" + copy.label(row.kind), row in selected) {
                            selected = if (it) selected + row else selected - row
                            if (!it && row.kind == Kind.PAYMENT_REQUEST) confirmed = false
                        }
                    }
                    if (reviewed?.hasPayment == true) {
                        HorizontalDivider()
                        SectionTitle(copy.yours, Icons.Outlined.Payments)
                        Text(s.payment.question)
                        PaymentChoices(intent) { intent = it }
                        if (amount != null) {
                            val value = String.format(Locale.forLanguageTag("en-IN"), "₹%,.2f", BigDecimal.valueOf(amount, 2))
                            Include(copy.amount + " · " + value, confirmed) { confirmed = it }
                        } else Text(s.payment.missingAmount, color = CsColors.TextSecondary)
                    }
                    if (reviewed != null) {
                        val hue = when (reviewed.interpretation.level) {
                            Level.DANGER -> CsColors.Danger
                            Level.CAUTION -> CsColors.Warn
                            else -> CsColors.Accent
                        }
                        Text(copy.estimate + " · " + s.level(reviewed),
                            Modifier.fillMaxWidth().glassPanel(hue, radius = 18.dp).padding(16.dp)
                                .semantics { liveRegion = LiveRegionMode.Polite },
                            style = MaterialTheme.typography.titleMedium, color = hue)
                    } else {
                        Text(s.localized("Select a detail to save or preview.", "सहेजने या देखने के लिए जानकारी चुनें।",
                            "जतन करण्यासाठी किंवा पाहण्यासाठी तपशील निवडा.", "Save ya preview ke liye detail chunein."),
                            Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = CsColors.TextSecondary)
                    }
                    Text(copy.preserve, color = CsColors.TextSecondary, style = MaterialTheme.typography.bodyMedium)
                    if (draft.savedAt > 0 && reviewed != null && !saving &&
                        reviewed == draft.copy(confirmedPaise = reviewed.confirmedPaise)) SyncChoice(draft)
                    OutlinedButton(onClick = { preview = reviewed }, enabled = reviewed != null && !saving,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Icon(Icons.Outlined.PictureAsPdf, null, Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(copy.preview)
                    }
                    if (failed) Text(copy.failed, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = CsColors.Danger)
                    Spacer(Modifier.height(8.dp))
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = close, enabled = !saving, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
                        Text(s.cancel)
                    }
                    GlowButton(s.save, onClick = {
                        if (reviewed != null && !saving) {
                            saving = true
                            scope.launch {
                                failed = !save(reviewed)
                                saving = false
                                if (!failed) close()
                            }
                        }
                    }, enabled = reviewed != null && !saving, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

// Give repeated actions a time context in the screen reader's list of buttons.
private fun Modifier.historyAction(action: String, at: Long) = heightIn(min = 48.dp).semantics {
    contentDescription = "$action · ${date(at)}"
}

private enum class HistoryFilter { ALL, WARNINGS, PAYMENTS }

@Composable
internal fun HistoryScreen(history: LocalHistory, onNewCheck: (() -> Unit)? = null, testHistory: @Composable () -> Unit = {}) {
    val s = LocalStrings.current
    val copy = remember(s) { SummaryStrings(s) }
    val state by history.state.collectAsState()
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf<CheckSummary?>(null) }
    var deleting by remember { mutableStateOf<SavedRecord?>(null) }
    var compare by remember(state.rows) { mutableStateOf(false) }
    val canCompare = remember(state.rows) {
        val now = System.currentTimeMillis()
        state.rows.asSequence().filter { InvestmentReview.eligible(it, now) }.take(2).count() == 2
    }
    var showOld by remember { mutableStateOf(false) }
    var deleteOld by remember { mutableStateOf(false) }
    val levels = remember(state.rows) { state.rows.associateWith { it.interpretation.level } }
    val warnings = remember(levels) {
        levels.filterValues { it == Level.DANGER || it == Level.CAUTION }.keys.toList()
    }
    val payments = remember(state.rows) { state.rows.filter { it.hasPayment } }
    val counts = buildMap {
        put(HistoryFilter.ALL, state.records.size)
        if (warnings.size in 1 until state.records.size) put(HistoryFilter.WARNINGS, warnings.size)
        if (payments.size in 1 until state.records.size) put(HistoryFilter.PAYMENTS, payments.size)
    }
    // Corrections, deletion and expiry can remove the last match while this tab is open.
    var filter by remember(counts.keys) { mutableStateOf(HistoryFilter.ALL) }
    val rows = when (filter) {
        HistoryFilter.ALL -> state.rows
        HistoryFilter.WARNINGS -> warnings
        HistoryFilter.PAYMENTS -> payments
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ScreenTitle(s.navHistory)
                testHistory()
            }
        }
        if (state.rows.size >= 2) item {
            val danger = levels.values.count { it == Level.DANGER }
            AssessmentBreakdown(state.rows.size, danger, warnings.size - danger)
        }
        if (!state.loaded && !state.failed) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        if (state.records.isNotEmpty() || state.failed) item {
            PrivacyNote(copy.privacy)
        }
        if (state.rotateKey) item { Text(copy.rotate, color = CsColors.Warn) }
        if (state.failed) {
            item { Text(copy.failed, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = CsColors.Danger) }
            item { GlowButton(copy.retry, { scope.launch { history.refresh() } }, icon = Icons.Outlined.Refresh) }
        } else if (state.loaded && state.records.isEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    EmptyHistory(copy, onNewCheck, state.legacy.entries.isNotEmpty() || state.legacy.damaged)
                }
            }
        }
        if (canCompare && filter == HistoryFilter.ALL) item {
            ActionRow(InvestmentStrings(s).title, Icons.AutoMirrored.Outlined.CompareArrows, CsColors.Accent) { compare = true }
        }
        if (counts.size > 1) item {
            val options = counts.keys.toList()
            val labels = options.map { option ->
                val label = when (option) {
                    HistoryFilter.ALL -> copy.all
                    HistoryFilter.WARNINGS -> copy.warnings
                    HistoryFilter.PAYMENTS -> copy.payments
                }
                "$label (${counts.getValue(option)})"
            }
            GlassSegments(labels, options.indexOf(filter), role = Role.RadioButton) { filter = options[it] }
        }
        items(rows, key = { it.id }) { row ->
            SummaryPanel(row, { editing = row }, { deleting = row })
        }
        if (filter == HistoryFilter.ALL) items(state.imported, key = { it.id }) { saved ->
            Column(Modifier.fillMaxWidth().glassPanel(CsColors.Warn).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SectionTitle(copy.imported, Icons.Outlined.History, CsColors.Warn)
                Text(date(saved.entry.at), color = CsColors.TextSecondary, style = MaterialTheme.typography.bodyMedium)
                Text(s.label(saved.entry.category), style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = { deleting = saved }, modifier = Modifier.align(Alignment.End).historyAction(s.delete, saved.entry.at)) {
                    Text(s.delete, color = CsColors.Danger)
                }
            }
        }
        if (filter == HistoryFilter.ALL && (state.legacy.entries.isNotEmpty() || state.legacy.damaged)) {
            item {
                Column(Modifier.fillMaxWidth().glassPanel(CsColors.Warn).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionTitle(copy.legacy, Icons.Outlined.History, CsColors.Warn)
                    if (state.legacy.damaged) Text(copy.damaged)
                    if (state.available.isNotEmpty() && !state.failed) {
                        OutlinedButton(onClick = { showOld = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                            Text(copy.reviewOlder + " (" + state.available.size + ")")
                        }
                    }
                    TextButton(onClick = { deleteOld = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(copy.removeOld, color = CsColors.Danger) }
                }
            }
        }
    }
    if (canCompare && compare) InvestmentComparison(state.rows) { compare = false }
    if (showOld && state.available.isNotEmpty() && !state.failed) {
        ReviewOlder(state.available, copy, close = { showOld = false }, save = history::importReviewed)
    }
    editing?.takeIf { it in state.rows }?.let { row ->
        ReviewSummary(row, row.confirmedPaise, { editing = null }, history::save)
    }
    val target = deleting
    if (target != null || deleteOld) {
        fun dismiss() { deleting = null; deleteOld = false }
        AlertDialog(onDismissRequest = ::dismiss,
            icon = { Icon(Icons.Outlined.DeleteOutline, null, tint = CsColors.Danger) },
            title = { Text(when (target) {
                null -> copy.removeOld
                is ReviewedLegacy -> s.delete + " · " + date(target.entry.at)
                is CheckSummary -> s.delete + " · " + date(target.savedAt)
            }) },
            text = { Text(if (target == null) copy.removeOriginals else copy.confirmDelete) },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch { if (target == null) history.deleteLegacy() else history.delete(target.id) }
                    dismiss()
                }) { Text(s.delete, color = CsColors.Danger) }
            }, dismissButton = { TextButton(onClick = ::dismiss) { Text(s.cancel) } })
    }
}

@Composable
private fun ReviewOlder(
    entries: List<LegacyEntry>, copy: SummaryStrings, close: () -> Unit,
    save: suspend (Set<LegacyEntry>) -> Boolean
) {
    val s = LocalStrings.current
    val scope = rememberCoroutineScope()
    var selected by remember(entries) { mutableStateOf(emptySet<LegacyEntry>()) }
    var saving by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    Dialog(onDismissRequest = { if (!saving) close() }, properties = DialogProperties(
        usePlatformDefaultWidth = false, securePolicy = SecureFlagPolicy.SecureOn)) {
        Box(Modifier.fillMaxSize().sentinelBackdrop()) {
            Column(Modifier.safeDrawingPadding().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(copy.legacy, Modifier.semantics { heading() }, fontSize = 21.sp,
                    color = CsColors.Warn, fontWeight = FontWeight.Bold)
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { Text(copy.importScope, color = CsColors.TextSecondary) }
                    items(entries) { entry ->
                        Include(date(entry.at) + "\n" + s.label(entry.category), entry in selected) {
                            if (!saving) selected = if (it) selected + entry else selected - entry
                        }
                    }
                }
                if (failed) Text(copy.failed, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = CsColors.Danger)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = close, enabled = !saving, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) {
                        Text(s.cancel)
                    }
                    GlowButton(s.save, modifier = Modifier.weight(1f), onClick = {
                        if (!saving && selected.isNotEmpty()) {
                            saving = true
                            scope.launch {
                                failed = !save(selected)
                                saving = false
                                if (!failed) close()
                            }
                        }
                    }, enabled = selected.isNotEmpty() && !saving)
                }
            }
        }
    }
}
