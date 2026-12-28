package com.example.scamcallmonitor.ui.help

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import com.example.scamcallmonitor.MainActivity
import com.example.scamcallmonitor.ui.*
import com.example.scamcallmonitor.ui.suiss.Alert

internal enum class Request { CALL, TALK }
internal enum class Subject { OMIT, PAYMENT, MESSAGE, CALL }

/** Edit by phrase. No field can receive checker text, addresses, contact data or location. */
internal data class CheckIn(val request: Request = Request.CALL, val subject: Subject = Subject.OMIT) {
    fun text(copy: CheckInStrings): String =
        listOfNotNull(copy.request(request), copy.subject(subject)).joinToString(" ")

    fun chooser(context: Context, copy: CheckInStrings): Intent {
        val note = Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, text(copy))
        return Intent.createChooser(note, null).putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS,
            arrayOf(ComponentName(context, MainActivity::class.java)))
    }
}

internal fun Context.openChooser(intent: Intent): Boolean = try {
    startActivity(intent)
    true
} catch (_: ActivityNotFoundException) {
    false
} catch (_: SecurityException) {
    false
}

@Composable
internal fun CheckInDialog(close: () -> Unit, share: (CheckIn) -> Boolean) {
    val s = LocalStrings.current
    val copy = remember(s) { CheckInStrings(s) }
    var draft by remember { mutableStateOf(CheckIn()) }
    var failed by remember { mutableStateOf(false) }
    Dialog(onDismissRequest = close, properties = DialogProperties(
        securePolicy = SecureFlagPolicy.SecureOn, usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().sentinelBackdrop().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                ScreenTitle(copy.title, copy.hint)
                Options(copy.edit, Request.entries, draft.request, copy::label) {
                    failed = false
                    draft = draft.copy(request = it)
                }
                Options(copy.reason, Subject.entries, draft.subject, copy::label) {
                    failed = false
                    draft = draft.copy(subject = it)
                }
                ReplyPreview(draft.text(copy))
                Row(Modifier.padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Outlined.Lock, null, Modifier.size(18.dp), tint = CsColors.TextSecondary)
                    Text(copy.privacy, color = CsColors.TextSecondary, style = MaterialTheme.typography.bodyMedium)
                }
                if (failed) {
                    Alert(CsColors.WarnContainer, CsColors.Warn, icon = Icons.Outlined.WarningAmber) {
                        Text(copy.failed)
                    }
                }
                GlowButton(copy.choose, { failed = !share(draft) }, icon = Icons.Outlined.Share)
                OutlinedButton(onClick = close, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(s.cancel)
                }
            }
        }
    }
}

@Composable
internal fun ReplyPreview(message: String) {
    val shape = RoundedCornerShape(24.dp, 24.dp, 24.dp, 6.dp)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Bottom) {
        IconTile(Icons.Outlined.ChatBubbleOutline)
        Text(message, Modifier.weight(1f)
            .background(Brush.linearGradient(listOf(CsColors.AccentContainer, CsColors.SurfaceRaised)), shape)
            .border(1.dp, CsColors.Accent.copy(alpha = .24f), shape)
            .padding(18.dp).semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.titleMedium, color = CsColors.TextPrimary)
    }
}

@Composable
private fun <T> Options(title: String, values: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    val stacked = LocalDensity.current.fontScale > 1.3f
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, Modifier.padding(start = 4.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        FlowRow(Modifier.fillMaxWidth().selectableGroup(), maxItemsInEachRow = if (stacked) 1 else 2,
            verticalArrangement = Arrangement.spacedBy(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            values.forEach { value ->
                val checked = selected == value
                val fill by animateColorAsState(if (checked) CsColors.AccentContainer else CsColors.Surface,
                    label = "Note choice")
                val ink = if (checked) CsColors.Accent else CsColors.TextSecondary
                val shape = RoundedCornerShape(24.dp)
                Row(Modifier.weight(1f).heightIn(min = 52.dp).clip(shape).background(fill)
                    .border(1.dp, if (checked) ink else CsColors.Divider, shape)
                    .selectable(selected = checked, role = Role.RadioButton) { onSelect(value) }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(if (checked) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                        null, Modifier.size(19.dp), tint = ink)
                    Text(label(value), style = MaterialTheme.typography.labelLarge, color = ink,
                        fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Medium)
                }
            }
        }
    }
}
