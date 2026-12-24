package com.example.scamcallmonitor.ui.help

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import com.example.scamcallmonitor.MainActivity
import com.example.scamcallmonitor.ui.AppStrings
import com.example.scamcallmonitor.ui.CsColors
import com.example.scamcallmonitor.ui.LocalStrings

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
        securePolicy = SecureFlagPolicy.SecureOn, usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = CsColors.Bg) {
            Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(copy.title, Modifier.semantics { heading() }, fontWeight = FontWeight.Bold, fontSize = 22.sp)
                Text(copy.hint, color = CsColors.TextSecondary)
                Text(draft.text(copy), Modifier.fillMaxWidth().background(CsColors.AccentContainer, RoundedCornerShape(16.dp))
                    .padding(18.dp).semantics { liveRegion = LiveRegionMode.Polite },
                    fontSize = 19.sp, lineHeight = 27.sp, color = CsColors.TextPrimary)
                Options(copy.edit, Request.entries, draft.request, copy::label) {
                    draft = draft.copy(request = it)
                }
                Options(copy.reason, Subject.entries, draft.subject, copy::label) {
                    draft = draft.copy(subject = it)
                }
                Text(copy.privacy, color = CsColors.TextSecondary, fontSize = 14.sp)
                if (failed) Text(copy.failed, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = CsColors.Warn)
                Button(onClick = { failed = !share(draft) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Icon(Icons.Outlined.Share, null)
                    Spacer(Modifier.width(10.dp))
                    Text(copy.choose, fontSize = 16.sp)
                }
                OutlinedButton(onClick = close, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(s.cancel)
                }
            }
        }
    }
}

@Composable
private fun <T> Options(title: String, values: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    Column {
        Text(title, Modifier.semantics { heading() }, fontWeight = FontWeight.SemiBold)
        FlowRow(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            values.forEach { value ->
                FilterChip(selected = selected == value, onClick = { onSelect(value) },
                    modifier = Modifier.heightIn(min = 48.dp).semantics { role = Role.RadioButton },
                    label = { Text(label(value)) },
                    leadingIcon = if (selected == value) {
                        { Icon(Icons.Outlined.Check, null, Modifier.size(18.dp),
                            tint = CsColors.OnAccent) }
                    } else null,
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = CsColors.Accent,
                        selectedLabelColor = CsColors.OnAccent, labelColor = CsColors.TextPrimary))
            }
        }
    }
}
