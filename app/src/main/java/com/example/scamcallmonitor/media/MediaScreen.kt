package com.example.scamcallmonitor.media

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.scamcallmonitor.ScamCallApplication
import com.example.scamcallmonitor.detection.TextScamChecker
import com.example.scamcallmonitor.ui.CsColors
import com.example.scamcallmonitor.ui.LocalStrings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible

@Composable
internal fun PackControls() {
    PackControl(false)
    PackControl(true)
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
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, CsColors.Outline),
        colors = CardDefaults.cardColors(containerColor = CsColors.Surface)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(if (audio) Icons.Outlined.GraphicEq else Icons.Outlined.DocumentScanner, null, tint = CsColors.Accent)
                Text(if (audio) copy.speech else copy.title, Modifier.semantics { heading() }, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
            if (audio) {
                Text("English · हिन्दी · मराठी · Hinglish", color = CsColors.TextSecondary)
                Text(copy.experimental, color = CsColors.TextSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    choices.forEach { model ->
                        FilterChip(chosen == model, enabled = !removing, onClick = {
                            chosen = model
                            failed = false
                            removalFailed = false
                        },
                            label = { Text("${model.label} · ${(model.bytes + 999999) / 1000000} MB") },
                            modifier = Modifier.heightIn(min = 48.dp))
                    }
                }
            } else Text(copy.size, color = CsColors.TextSecondary)
            Text(when (installed) {
                true -> copy.installed + (active?.let { " · ${it.label}" } ?: "")
                false -> copy.absent
                null -> copy.busy
            }, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = CsColors.Accent,
                fontWeight = FontWeight.SemiBold)
            if (included) {
                Text(copy.included)
                return@Column
            }
            Text(if (audio) copy.packFile(chosen) else copy.detail)
            if (failed || removalFailed) Text(if (removalFailed) copy.removalError else copy.packError,
                Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = CsColors.Warn)
            OutlinedButton(onClick = { picker.launch(MediaActivity.intent(context, true, chosen.takeIf { audio })) },
                enabled = installed != null, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(copy.import)
            }
            if (installed == true && onImported == null) {
                TextButton(onClick = { failed = false; removing = true },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(copy.remove) }
            }
        }
    }
}

@Composable
internal fun MediaScreen(draft: MediaDraft?, checking: Boolean, cancel: () -> Unit, confirm: (String, Long?) -> Unit) {
    val s = LocalStrings.current
    val copy = remember(s) { MediaStrings(s) }
    Surface(Modifier.fillMaxSize(), color = CsColors.Bg) {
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
            Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
                LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    if (draft == null || checking) {
                        item {
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                            Text(copy.busy, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                        }
                    } else {
                        item { Text(copy.review, Modifier.semantics { heading() }, fontWeight = FontWeight.Bold, fontSize = 24.sp) }
                        if (image != null) item {
                            Text(copy.region(image), color = CsColors.Accent, fontWeight = FontWeight.SemiBold)
                        }
                        item { Text(copy.caution, color = CsColors.TextSecondary) }
                        if (speech?.partialWords == true) item {
                            Text(copy.partialHint, color = CsColors.Warn, fontWeight = FontWeight.SemiBold)
                        }
                        if (speech != null && speech.gaps.isNotEmpty()) item {
                            Text(copy.gapHint, color = CsColors.Warn)
                        }
                        itemsIndexed(lines) { index, text ->
                            speech?.gaps?.get(index)?.let { GapLabel(copy, it) }
                            val label = spans.getOrNull(index)?.let { "${time(it.start)} – ${time(it.end)}" } ?: copy.title
                            OutlinedTextField(value = text,
                                onValueChange = {
                                    if (it.length <= TextScamChecker.MAX_CHARS &&
                                        lines.sumOf { line -> line.length + 1 } - text.length + it.length - 1 <= TextScamChecker.MAX_CHARS)
                                        lines[index] = MediaText.mask(it)
                                },
                                label = { Text(label) }, minLines = if (image != null) 4 else 2, maxLines = 10,
                                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password),
                                modifier = Modifier.fillMaxWidth().semantics { password() })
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
                                    TextButton(onClick = { lines[index] = alternate },
                                        enabled = lines.sumOf { it.length } + lines.size - 1 - text.length +
                                            alternate.length <= TextScamChecker.MAX_CHARS,
                                        modifier = Modifier.heightIn(min = 48.dp)) {
                                        Text(title)
                                    }
                                }
                            }
                        }
                        if (image?.amount != null) item {
                            OutlinedTextField(value = amount, onValueChange = {
                                if (it.matches(Regex("""[0-9]{0,5}(?:\.[0-9]{0,2})?"""))) amount = it
                            }, label = { Text(copy.amount) }, supportingText = { Text(copy.amountHint) },
                                isError = amount.isNotEmpty() && ScreenshotAmount.paise(amount) == null,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.fillMaxWidth())
                        }
                        speech?.gaps?.get(lines.size)?.let { gap -> item { GapLabel(copy, gap) } }
                        item {
                            Button(onClick = { confirm(speech?.reviewedText(lines) ?: lines.single(), ScreenshotAmount.paise(amount)) },
                                enabled = lines.any { line -> line.any(Char::isLetter) } &&
                                    (amount.isEmpty() || ScreenshotAmount.paise(amount) != null),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(copy.confirm) }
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
private fun GapLabel(copy: MediaStrings, gap: IntRange) {
    Text("${copy.gap} · ${time(gap.first)} – ${time(gap.last + 1)}", color = CsColors.Warn,
        modifier = Modifier.padding(bottom = 8.dp))
}

private fun time(centiseconds: Int) = String.format(java.util.Locale.ROOT, "%02d:%02d",
    centiseconds / 6000, centiseconds / 100 % 60)
