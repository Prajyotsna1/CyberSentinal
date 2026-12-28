package com.example.scamcallmonitor.media

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.scamcallmonitor.ScamCallApplication
import com.example.scamcallmonitor.detection.TextScamChecker
import com.example.scamcallmonitor.ui.*
import com.example.scamcallmonitor.ui.suiss.Alert
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible

@Composable
internal fun PackControls() {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PackControl(false)
        PackControl(true)
    }
}

@Composable
internal fun PackControl(audio: Boolean, requestedLanguage: String? = null, onImported: (() -> Unit)? = null) {
    val s = LocalStrings.current
    val copy = remember(s) { MediaStrings(s) }
    val context = LocalContext.current
    val pack = ScamCallApplication.instance.ocr
    val speech = ScamCallApplication.instance.speech
    val requested = if (requestedLanguage == "hi-Latn") "hi" else requestedLanguage
    val choices = SpeechModel.entries.filter {
        requested == null || it.language == null || it.language == requested
    }
    var chosen by remember(requested) {
        mutableStateOf(choices.firstOrNull { it.language == requested } ?: SpeechModel.Tiny)
    }
    val included = audio && speech.included(chosen)
    var active by remember { mutableStateOf<SpeechModel?>(null) }
    var installed by remember { mutableStateOf<Boolean?>(null) }
    var revision by remember { mutableIntStateOf(0) }
    var failed by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf(false) }
    var removalFailed by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        failed = it.resultCode != Activity.RESULT_OK && it.resultCode != Activity.RESULT_CANCELED
        removalFailed = false
        revision++
        if (it.resultCode == Activity.RESULT_OK) onImported?.invoke()
    }
    LaunchedEffect(revision, removing, chosen) {
        installed = null
        try {
            val slot = chosen
            if (removing) removalFailed = !runInterruptible(Dispatchers.IO) { if (audio) speech.remove(slot) else pack.remove() }
            installed = runInterruptible(Dispatchers.IO) {
                if (audio) {
                    val model = speech.current(slot)
                    active = model
                    model != null
                } else pack.installed()
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            installed = false
            failed = true
        } finally {
            removing = false
        }
    }
    // A missing reader opened from a check should take the user directly to setup.
    val inline = onImported != null
    var expanded by rememberSaveable { mutableStateOf(false) }
    val open = inline || expanded
    val angle by animateFloatAsState(if (open) 180f else 0f, label = "Reader disclosure")
    val tint = if (audio) CsColors.Safe else CsColors.CatLoanLottery
    Column(Modifier.fillMaxWidth().glassPanel(tint)) {
        val action = if (inline) Modifier else Modifier.semantics {
            if (expanded) collapse { expanded = false; true }
            else expand { expanded = true; true }
        }.clickable(role = Role.Button) { expanded = !expanded }
        Row(Modifier.fillMaxWidth().then(action).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconTile(if (audio) Icons.Outlined.GraphicEq else Icons.Outlined.DocumentScanner, tint)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(if (audio) copy.speech else copy.title, Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleMedium)
                Text(when (installed) {
                    true -> copy.installed + (active?.let { " · ${it.label}" } ?: "")
                    false -> copy.absent
                    null -> copy.busy
                }, Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    color = if (installed == true) CsColors.Safe else CsColors.TextSecondary,
                    style = MaterialTheme.typography.bodyMedium)
            }
            if (!inline) Icon(Icons.Outlined.ExpandMore, null, Modifier.rotate(angle), tint = CsColors.TextMuted)
        }
        if (open) Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            HorizontalDivider()
            if (audio) {
                Text("English · हिन्दी · मराठी · Hinglish", style = MaterialTheme.typography.titleMedium)
                Text(copy.experimental, color = CsColors.TextSecondary, style = MaterialTheme.typography.bodyMedium)
                FlowRow(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    choices.forEach { model ->
                        FilterChip(chosen == model, enabled = !removing, onClick = {
                            chosen = model
                            failed = false
                            removalFailed = false
                        },
                            label = { Text("${model.label} · ${(model.bytes + 999999) / 1000000} MB",
                                Modifier.padding(vertical = 8.dp)) },
                            shape = RoundedCornerShape(24.dp),
                            leadingIcon = {
                                Icon(if (model == chosen) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                                    null, Modifier.size(19.dp))
                            },
                            colors = FilterChipDefaults.filterChipColors(containerColor = CsColors.Surface,
                                selectedContainerColor = CsColors.Accent, selectedLabelColor = CsColors.OnAccent,
                                selectedLeadingIconColor = CsColors.OnAccent),
                            modifier = Modifier.heightIn(min = 48.dp).semantics { role = Role.RadioButton })
                    }
                }
            } else Text(copy.size, color = CsColors.TextSecondary)
            if (included) {
                Text(copy.included, color = CsColors.Safe)
            } else {
                Text(if (audio) copy.packFile(chosen) else copy.detail, style = MaterialTheme.typography.bodyMedium)
                if (failed || removalFailed) {
                    Alert(CsColors.WarnContainer, CsColors.Warn, icon = Icons.Outlined.WarningAmber) {
                        Text(if (removalFailed) copy.removalError else copy.packError)
                    }
                }
                GlowButton(copy.import,
                    { picker.launch(MediaActivity.intent(context, true, chosen.takeIf { audio })) },
                    icon = Icons.Outlined.FileOpen, enabled = installed != null && !removing)
                if (installed == true && !inline) {
                    // Tiny and Base share a slot. Always show the actual model that would be removed.
                    var ask by remember(active, chosen) { mutableStateOf(false) }
                    TextButton(onClick = { ask = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        colors = ButtonDefaults.textButtonColors(contentColor = CsColors.Danger)) {
                        Icon(Icons.Outlined.DeleteOutline, null, Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(copy.remove)
                    }
                    if (ask) {
                        AlertDialog(onDismissRequest = { ask = false },
                            icon = { Icon(Icons.Outlined.DeleteOutline, null, tint = CsColors.Danger) },
                            title = { Text(copy.remove) },
                            text = { Text(active?.let { "${copy.speech} · ${it.label}" } ?: "${copy.title} · ${copy.size}") },
                            confirmButton = {
                                TextButton(onClick = {
                                    ask = false
                                    failed = false
                                    removing = true
                                }) { Text(copy.remove, color = CsColors.Danger) }
                            },
                            dismissButton = { TextButton(onClick = { ask = false }) { Text(s.cancel) } })
                    }
                }
            }
        }
    }
}

@Composable
internal fun MediaScreen(draft: MediaDraft?, checking: Boolean, cancel: () -> Unit, confirm: (String, Long?) -> Unit) {
    val s = LocalStrings.current
    val copy = remember(s) { MediaStrings(s) }
    Box(Modifier.fillMaxSize().sentinelBackdrop().safeDrawingPadding().imePadding(),
        contentAlignment = Alignment.TopCenter) {
        CompositionLocalProvider(LocalSaveableStateRegistry provides null) {
            val image = draft as? ScreenshotDraft
            val speech = draft as? SpeechDraft
            val spans = speech?.spans.orEmpty()
            val lines = remember(draft) {
                mutableStateListOf<String>().apply {
                    if (image != null) add(image.text) else addAll(spans.map { it.text })
                }
            }
            var amount by remember(draft) { mutableStateOf(image?.amount.orEmpty()) }
            // Keep Cancel reachable when large text or the keyboard reduces the review viewport.
            Column(Modifier.widthIn(max = 640.dp).fillMaxSize()) {
                LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    if (draft == null || checking) {
                        item {
                            Column(Modifier.fillMaxWidth().glassPanel().padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                Box(contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(Modifier.size(72.dp), trackColor = CsColors.Divider)
                                    Icon(Icons.Outlined.Lock, null, Modifier.size(26.dp), tint = CsColors.Accent)
                                }
                                Text(copy.busy, Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                                    style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                            }
                        }
                    } else {
                        // Compose the first field with the introduction, including at large font scales.
                        itemsIndexed(lines) { index, text ->
                            if (index == 0) ReviewIntro(copy, image, speech)
                            speech?.gaps?.get(index)?.let { GapLabel(copy, it) }
                            val label = spans.getOrNull(index)?.let { "${time(it.start)} – ${time(it.end)}" } ?: copy.title
                            var tooLong by remember { mutableStateOf(false) }
                            OutlinedTextField(value = text,
                                onValueChange = {
                                    tooLong = it.length > TextScamChecker.MAX_CHARS ||
                                        lines.sumOf { line -> line.length + 1 } - text.length + it.length - 1 > TextScamChecker.MAX_CHARS
                                    if (!tooLong) lines[index] = MediaText.mask(it)
                                },
                                label = { Text(label) }, minLines = if (image != null) 4 else 2, maxLines = 10,
                                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password),
                                shape = RoundedCornerShape(20.dp), colors = reviewColors(), isError = tooLong,
                                modifier = Modifier.fillMaxWidth().semantics { password() })
                            if (tooLong) Text(s.payment.tooLong, Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                                color = CsColors.Danger, style = MaterialTheme.typography.bodyMedium)
                            val span = spans.getOrNull(index)
                            if (span != null && (text == span.text || text == span.original || text == span.english)) {
                                val choices = listOf(
                                    span.original to copy.useOriginal,
                                    span.english to copy.useMixed,
                                    span.text to when {
                                        span.english == null -> copy.useMixed
                                        span.original == null -> copy.useOriginal
                                        else -> copy.useBalanced
                                    }
                                )
                                for ((alternate, title) in choices) {
                                    if (alternate == null || alternate == text) continue
                                    FilledTonalButton(onClick = { tooLong = false; lines[index] = alternate },
                                        enabled = lines.sumOf { it.length } + lines.size - 1 - text.length +
                                            alternate.length <= TextScamChecker.MAX_CHARS,
                                        modifier = Modifier.padding(top = 8.dp).heightIn(min = 48.dp)) {
                                        Text(title)
                                    }
                                }
                            }
                        }
                        if (image?.amount != null) item {
                            OutlinedTextField(value = amount, onValueChange = {
                                if (it.matches(Regex("""[0-9]{0,5}(?:\.[0-9]{0,2})?"""))) amount = it
                            }, label = { Text(copy.amount) }, supportingText = { Text(copy.amountHint) },
                                trailingIcon = if (amount.isEmpty()) null else ({
                                    IconButton(onClick = { amount = "" }) {
                                        Icon(Icons.Outlined.Close, s.clear)
                                    }
                                }),
                                isError = amount.isNotEmpty() && ScreenshotAmount.paise(amount) == null,
                                shape = RoundedCornerShape(20.dp), colors = reviewColors(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.fillMaxWidth())
                        }
                        speech?.gaps?.get(lines.size)?.let { gap -> item { GapLabel(copy, gap) } }
                        item {
                            GlowButton(copy.confirm, {
                                confirm(speech?.reviewedText(lines) ?: lines.single(), ScreenshotAmount.paise(amount))
                            }, icon = Icons.Outlined.Check, enabled = lines.any { line -> line.any(Char::isLetter) } &&
                                (amount.isEmpty() || ScreenshotAmount.paise(amount) != null))
                        }
                    }
                }
                OutlinedButton(onClick = cancel,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp).heightIn(min = 48.dp)) {
                    Text(s.cancel)
                }
            }
        }
    }
}

@Composable
private fun reviewColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = CsColors.Surface,
    unfocusedContainerColor = CsColors.Surface,
    errorContainerColor = CsColors.Surface,
    unfocusedBorderColor = CsColors.Outline,
    focusedBorderColor = CsColors.Accent,
    unfocusedLabelColor = CsColors.TextSecondary
)

@Composable
private fun ReviewIntro(copy: MediaStrings, image: ScreenshotDraft?, speech: SpeechDraft?) {
    Column(Modifier.fillMaxWidth().padding(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenTitle(copy.review)
        Column(Modifier.fillMaxWidth().glassPanel().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (image != null) {
                SectionTitle(copy.region(image), Icons.Outlined.DocumentScanner, CsColors.CatLoanLottery)
            } else if (speech != null) {
                SectionTitle("${copy.audioTitle} · ${time(speech.duration)}", Icons.Outlined.GraphicEq)
                // Map only recognized intervals. Empty regions can be silence or missed speech.
                val base = CsColors.Divider
                val fill = Brush.horizontalGradient(listOf(CsColors.Accent, CsColors.Safe))
                Canvas(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))) {
                    drawRect(base)
                    val unit = size.width / speech.duration
                    speech.spans.forEach { span ->
                        drawRect(fill, Offset(span.start * unit, 0f), Size((span.end - span.start) * unit, size.height))
                    }
                }
            }
            Text(copy.caution, color = CsColors.TextSecondary, style = MaterialTheme.typography.bodyMedium)
        }
        if (speech?.incomplete == true) {
            Alert(CsColors.WarnContainer, CsColors.Warn, icon = Icons.Outlined.WarningAmber) {
                if (speech.partialWords) Text(copy.partialHint)
                if (speech.gaps.isNotEmpty()) Text(copy.gapHint)
            }
        }
    }
}

@Composable
private fun GapLabel(copy: MediaStrings, gap: IntRange) {
    Text("${copy.gap} · ${time(gap.first)} – ${time(gap.last + 1)}", color = CsColors.Warn,
        modifier = Modifier.padding(bottom = 8.dp))
}

private fun time(centiseconds: Int) = String.format(java.util.Locale.ROOT, "%02d:%02d",
    centiseconds / 6000, centiseconds / 100 % 60)
