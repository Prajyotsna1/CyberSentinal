package com.example.scamcallmonitor.ui.history

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import com.example.scamcallmonitor.detection.PaymentIntent
import com.example.scamcallmonitor.detection.check.Level
import com.example.scamcallmonitor.detection.check.Kind
import com.example.scamcallmonitor.history.*
import com.example.scamcallmonitor.ui.*
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private fun date(at: Long): String = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault())
    .format(DateTimeFormatter.ofPattern("d MMM yyyy · HH:mm", AppLanguageState.language.value.locale))

internal fun AppStrings.level(row: CheckSummary) = when (row.interpretation.level) {
    Level.DANGER -> check.danger
    Level.CAUTION -> check.caution
    Level.NO_CLEAR_WARNING -> if (row.hasPayment) payment.title else checkVerdictSafe
    Level.UNABLE -> check.unable
}

@Composable
internal fun SummaryCard(row: CheckSummary, onOpen: () -> Unit) {
    val s = LocalStrings.current
    val copy = remember(s) { SummaryStrings(s) }
    Card(onClick = onOpen, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CsColors.Surface)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(date(row.savedAt), color = CsColors.TextSecondary, fontSize = 13.sp)
            Text(row.readings.distinctBy { it.item }.joinToString(" + ") { copy.origin(it) },
                color = CsColors.Accent, fontWeight = FontWeight.SemiBold)
            Text(copy.label(row.readings.first().kind), fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(copy.estimate + " · " + s.level(row), color = CsColors.TextSecondary)
        }
    }
}

@Composable
private fun Include(label: String, selected: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(selected, role = Role.Checkbox, onValueChange = change)
        .heightIn(min = 52.dp).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically,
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
        Surface(Modifier.fillMaxSize(), color = CsColors.Bg) {
            val report = preview
            if (report != null) {
                ReportPreview(report, edit = { preview = null }, cancel = close)
            } else Column(Modifier.safeDrawingPadding().padding(horizontal = 18.dp)) {
                Text(copy.review, Modifier.padding(vertical = 14.dp).semantics { heading() },
                    fontSize = 23.sp, fontWeight = FontWeight.Bold)
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(copy.privacy, color = CsColors.TextSecondary)
                    Text(copy.readings, Modifier.semantics { heading() }, color = CsColors.Accent,
                        fontWeight = FontWeight.Bold)
                    draft.readings.forEach { row ->
                        val first = if (row == reviewed?.readings?.firstOrNull()) copy.first + " · " else ""
                        Include(first + copy.origin(row) + " " + row.item + "\n" + copy.label(row.kind), row in selected) {
                            selected = if (it) selected + row else selected - row
                            if (!it && row.kind == Kind.PAYMENT_REQUEST) confirmed = false
                        }
                    }
                    if (reviewed?.hasPayment == true) {
                        HorizontalDivider()
                        Text(copy.yours, color = CsColors.Accent, fontWeight = FontWeight.Bold)
                        Text(s.payment.question)
                        PaymentChoices(intent) { intent = it }
                        if (amount != null) {
                            val value = String.format(Locale.forLanguageTag("en-IN"), "₹%,.2f", BigDecimal.valueOf(amount, 2))
                            Include(copy.amount + " · " + value, confirmed) { confirmed = it }
                        } else Text(s.payment.missingAmount, color = CsColors.TextSecondary)
                    }
                    HorizontalDivider()
                    if (reviewed != null) Text(copy.estimate + " · " + s.level(reviewed),
                        Modifier.semantics { liveRegion = LiveRegionMode.Polite }, fontWeight = FontWeight.Bold)
                    Text(copy.preserve, color = CsColors.TextSecondary)
                    if (draft.savedAt > 0 && reviewed != null && !saving &&
                        reviewed == draft.copy(confirmedPaise = reviewed.confirmedPaise)) SyncChoice(draft)
                    OutlinedButton(onClick = { preview = reviewed }, enabled = reviewed != null && !saving,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(copy.preview) }
                    if (failed) Text(copy.failed, color = CsColors.Danger)
                    Spacer(Modifier.height(8.dp))
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = close, enabled = !saving, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                        Text(s.cancel)
                    }
                    Button(onClick = {
                        if (reviewed != null && !saving) {
                            saving = true
                            scope.launch {
                                failed = !save(reviewed)
                                saving = false
                                if (!failed) close()
                            }
                        }
                    }, enabled = reviewed != null && !saving, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                        Text(s.save)
                    }
                }
            }
        }
    }
}

private enum class HistoryFilter { ALL, WARNINGS, PAYMENTS }

@Composable
internal fun HistoryScreen(history: LocalHistory, testHistory: @Composable () -> Unit = {}) {
    val s = LocalStrings.current
    val copy = remember(s) { SummaryStrings(s) }
    val state by history.state.collectAsState()
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf<CheckSummary?>(null) }
    var deleting by remember { mutableStateOf<SavedRecord?>(null) }
    var showOld by remember { mutableStateOf(false) }
    var deleteOld by remember { mutableStateOf(false) }
    val warnings = remember(state.rows) {
        state.rows.filter { it.interpretation.level in listOf(Level.DANGER, Level.CAUTION) }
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
            Text(s.navHistory, Modifier.semantics { heading() }, fontSize = 25.sp, fontWeight = FontWeight.Bold)
        }
        item { testHistory() }
        item { Text(copy.privacy, color = CsColors.TextSecondary) }
        if (state.rotateKey) item { Text(copy.rotate, color = CsColors.Warn) }
        if (state.failed) {
            item { Text(copy.failed, color = CsColors.Danger) }
            item { OutlinedButton(onClick = { scope.launch { history.refresh() } }) { Text(copy.retry) } }
        } else if (state.loaded && state.records.isEmpty()) {
            item { Text(copy.empty, color = CsColors.Accent, fontWeight = FontWeight.SemiBold) }
        }
        if (counts.size > 1) item {
            FlowRow(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                counts.forEach { (option, count) ->
                    val label = when (option) {
                        HistoryFilter.ALL -> copy.all
                        HistoryFilter.WARNINGS -> copy.warnings
                        HistoryFilter.PAYMENTS -> copy.payments
                    }
                    FilterChip(selected = filter == option, onClick = { filter = option },
                        modifier = Modifier.heightIn(min = 48.dp), label = { Text("$label ($count)") })
                }
            }
        }
        items(rows, key = { it.id }) { row ->
            Column {
                SummaryCard(row) { editing = row }
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = { editing = row }) { Text(s.change) }
                    TextButton(onClick = { deleting = row }) { Text(s.delete, color = CsColors.Danger) }
                }
            }
        }
        if (filter == HistoryFilter.ALL) items(state.imported, key = { it.id }) { saved ->
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = CsColors.Surface)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(copy.imported, color = CsColors.Warn, fontWeight = FontWeight.SemiBold)
                    Text(date(saved.entry.at), color = CsColors.TextSecondary)
                    Text(s.label(saved.entry.category), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    TextButton(onClick = { deleting = saved }, modifier = Modifier.align(Alignment.End)) {
                        Text(s.delete, color = CsColors.Danger)
                    }
                }
            }
        }
        if (filter == HistoryFilter.ALL && (state.legacy.entries.isNotEmpty() || state.legacy.damaged)) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    HorizontalDivider()
                    Text(copy.legacy, fontWeight = FontWeight.Bold, color = CsColors.Warn)
                    if (state.legacy.damaged) Text(copy.damaged)
                    if (state.available.isNotEmpty() && !state.failed) {
                        OutlinedButton(onClick = { showOld = true }) {
                            Text(copy.reviewOlder + " (" + state.available.size + ")")
                        }
                    }
                    TextButton(onClick = { deleteOld = true }) { Text(copy.removeOld, color = CsColors.Danger) }
                }
            }
        }
    }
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
        Surface(Modifier.fillMaxSize(), color = CsColors.Bg) {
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
                if (failed) Text(copy.failed, color = CsColors.Danger)
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    OutlinedButton(onClick = close, enabled = !saving) { Text(s.cancel) }
                    Button(onClick = {
                        if (!saving && selected.isNotEmpty()) {
                            saving = true
                            scope.launch {
                                failed = !save(selected)
                                saving = false
                                if (!failed) close()
                            }
                        }
                    }, enabled = selected.isNotEmpty() && !saving) { Text(s.save) }
                }
            }
        }
    }
}
