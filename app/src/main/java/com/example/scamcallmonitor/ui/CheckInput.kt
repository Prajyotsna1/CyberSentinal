package com.example.scamcallmonitor.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.*
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.scamcallmonitor.detection.TextScamChecker
import com.example.scamcallmonitor.detection.check.Limitation
import com.example.scamcallmonitor.media.MediaStrings

@Composable
internal fun InputHelp() {
    val s = LocalStrings.current
    val title = s.localized("What can I check?", "क्या जाँच सकते हैं?", "काय तपासू शकतो?", "Kya check kar sakte hain?")
    var show by remember { mutableStateOf(false) }
    IconButton(onClick = { show = true }, modifier = Modifier.glassPanel(radius = 24.dp)) {
        Icon(Icons.Outlined.Info, title, tint = CsColors.TextMuted, modifier = Modifier.size(21.dp))
    }
    if (show) {
        val copy = remember(s) { MediaStrings(s) }
        AlertDialog(onDismissRequest = { show = false }, title = { Text(title) }, text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(s.checkSubtitle, color = CsColors.TextPrimary)
                Text(s.checkHint)
                Text(s.payment.tooLong)
                Text(s.localized("For a UPI QR code, choose an image from your phone.",
                    "UPI क्यूआर कोड के लिए अपने फ़ोन से तस्वीर चुनें।",
                    "UPI क्यूआर कोडसाठी तुमच्या फोनमधील चित्र निवडा.",
                    "UPI QR code ke liye phone se photo chunein."))
                HorizontalDivider()
                Text(copy.pick, color = CsColors.Accent, fontWeight = FontWeight.Bold)
                Text(copy.limits)
                Text(copy.audioPick, color = CsColors.Safe, fontWeight = FontWeight.Bold)
                Text(copy.audioLimits)
            }
        }, confirmButton = { TextButton(onClick = { show = false }) { Text(s.close) } })
    }
}

@Composable
internal fun CheckInput(
    restorePicker: Boolean, onRestored: () -> Unit, onEdit: () -> Unit,
    onCheck: (String, Limitation?) -> Unit, onMedia: (String?) -> Unit, onChoose: () -> Unit,
    bringEditorIntoView: Boolean = false
) {
    val s = LocalStrings.current
    // Keep the editor in memory only. rememberTextFieldState would register it for restoration.
    val editor = remember { TextFieldState() }
    val draft = editor.text
    val field = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    val frame = RoundedCornerShape(28.dp)
    val edge by animateColorAsState(if (focused) CsColors.Accent else CsColors.Accent.copy(.14f), label = "Editor edge")
    val hidden = s.localized("Digits hidden", "अंक छिपे हैं", "अंक लपवले आहेत", "Digits hidden")
    val viewport = remember { BringIntoViewRequester() }
    LaunchedEffect(focused, bringEditorIntoView) {
        if (focused || bringEditorIntoView) viewport.bringIntoView()
    }
    Column(Modifier.fillMaxWidth().bringIntoViewRequester(viewport).glassPanel(radius = 28.dp)
        .border(if (focused) 2.dp else 1.dp, edge, frame)) {
        // Never put a draft or the text field's internal editing state in the activity bundle.
        CompositionLocalProvider(LocalSaveableStateRegistry provides null) {
            TextField(
                state = editor,
                inputTransformation = {
                    onEdit()
                    if (length > TextScamChecker.MAX_CHARS) {
                        revertAllChanges()
                        onCheck("", Limitation.TOO_LONG)
                    }
                },
                interactionSource = interactions,
                modifier = Modifier.fillMaxWidth().focusRequester(field)
                    .semantics { password(); contentDescription = s.checkSubtitle },
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password),
                outputTransformation = {
                    // A one-for-one substitution preserves cursor stops between digits.
                    val text = asCharSequence()
                    for (i in text.indices) if (text[i].isDigit()) replace(i, i + 1, "•")
                },
                lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 2, maxHeightInLines = 6),
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 18.dp),
                placeholder = { Text(s.checkSubtitle, color = CsColors.TextMuted,
                    style = MaterialTheme.typography.bodyLarge) },
                trailingIcon = if (draft.isEmpty()) null else ({
                    IconButton(onClick = { editor.clearText(); onEdit() }) {
                        Icon(Icons.Outlined.Close, s.clear, tint = CsColors.TextSecondary)
                    }
                }),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                    focusedTextColor = CsColors.TextPrimary, unfocusedTextColor = CsColors.TextPrimary,
                    cursorColor = CsColors.Accent
                )
            )
        }
        FlowRow(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically,
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.padding(end = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Lock, null, Modifier.size(15.dp), tint = CsColors.TextMuted)
                Text(hidden, style = MaterialTheme.typography.bodySmall, color = CsColors.TextMuted)
            }
            CheckFeedback { source, highlight ->
                val interactions = source ?: remember { MutableInteractionSource() }
                Button(
                    onClick = {
                        if (draft.isBlank()) {
                            field.requestFocus()
                            keyboard?.show()
                        } else onCheck(draft.toString(), null)
                    },
                    modifier = Modifier.widthIn(min = 166.dp).heightIn(min = 52.dp).pressScale(interactions).primaryFinish(),
                    interactionSource = interactions,
                    shapes = ButtonDefaults.shapes(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (highlight) Color.Black.copy(.2f) else Color.Transparent,
                        contentColor = CsColors.ButtonInk),
                    contentPadding = PaddingValues(horizontal = 30.dp, vertical = 12.dp)
                ) {
                    Icon(Icons.Outlined.DocumentScanner, null, Modifier.size(21.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(s.checkButton, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
    if (draft.isEmpty()) MediaActions(restorePicker, onRestored, onMedia, onChoose)
}

@Composable
private fun MediaActions(
    restorePicker: Boolean, onRestored: () -> Unit, onMedia: (String?) -> Unit, onChoose: () -> Unit
) {
    val s = LocalStrings.current
    val copy = remember(s) { MediaStrings(s) }
    val pickerFocus = remember { FocusRequester() }
    val pickerView = remember { BringIntoViewRequester() }
    LaunchedEffect(restorePicker) {
        if (restorePicker) {
            pickerView.bringIntoView()
            pickerFocus.requestFocus()
            onRestored()
        }
    }
    var choosing by remember { mutableStateOf(false) }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val stacked = maxWidth < 316.dp || LocalDensity.current.fontScale > 1.18f
        FlowRow(Modifier.fillMaxWidth(), maxItemsInEachRow = if (stacked) 1 else 3,
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            MediaButton(s.payment.pickQr, Icons.Outlined.QrCodeScanner, 0, stacked,
                Modifier.weight(1f).bringIntoViewRequester(pickerView).focusRequester(pickerFocus)
                    .focusProperties { canFocus = true }, onClick = onChoose)
            MediaButton(copy.pick, Icons.Outlined.Image, 1, stacked, Modifier.weight(1f)) { onMedia(null) }
            MediaButton(copy.audioPick, Icons.Outlined.GraphicEq, 2, stacked, Modifier.weight(1f).semantics { selected = choosing }, choosing) {
                choosing = !choosing
            }
        }
    }
    if (choosing) {
        androidx.activity.compose.BackHandler { choosing = false }
        val request = remember { BringIntoViewRequester() }
        LaunchedEffect(Unit) { request.bringIntoView() }
        Column(Modifier.fillMaxWidth().bringIntoViewRequester(request)
            .glassPanel(CsColors.Safe).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(copy.languageLabel, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            Text(copy.audioLimits, color = CsColors.TextSecondary, style = MaterialTheme.typography.bodyMedium)
            Text(copy.experimental, color = CsColors.TextSecondary, style = MaterialTheme.typography.bodyMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((tag, label) in listOf("en" to "English", "hi" to "हिन्दी", "mr" to "मराठी", "hi-Latn" to "Hinglish")) {
                    FilledTonalButton(onClick = { onMedia(tag) }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Icon(Icons.Outlined.AudioFile, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(label)
                    }
                }
            }
        }
    }
}

@Composable
private fun MediaButton(
    label: String, icon: ImageVector, position: Int, stacked: Boolean, modifier: Modifier,
    active: Boolean = false, onClick: () -> Unit
) {
    val c = CsColors
    val tint = if (position == 1) c.material.secondary else c.Accent
    val press = remember { MutableInteractionSource() }
    val angle by animateFloatAsState(if (active) 180f else 0f, label = "Audio menu")
    val tile = modifier.pressScale(press)
        .glassPanel(tint, 22.dp, vivid = true)
        .then(if (active) Modifier.border(1.5.dp, tint, RoundedCornerShape(22.dp)) else Modifier)
        .clickable(press, LocalIndication.current, role = Role.Button, onClick = onClick)
    if (stacked) {
        Row(tile.heightIn(min = 64.dp).padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconTile(icon, tint)
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Icon(if (position == 2) Icons.Outlined.ExpandMore else Icons.Outlined.ChevronRight,
                null, Modifier.rotate(angle), tint = c.TextSecondary)
        }
    } else {
        Column(tile.heightIn(min = 98.dp).padding(horizontal = 2.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)) {
            Box(Modifier.size(44.dp).background(Brush.verticalGradient(listOf(
                tint.copy(if (c.dark) .18f else .14f), tint.copy(.04f))), RoundedCornerShape(24.dp))
                .border(1.dp, Brush.linearGradient(listOf(Color.White.copy(.65f), tint.copy(.06f),
                    tint.copy(.27f))), RoundedCornerShape(24.dp)), contentAlignment = Alignment.Center) {
                Icon(icon, null, Modifier.size(24.dp), tint = tint)
            }
            Text(label, Modifier.fillMaxWidth(), style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
        }
    }
}
