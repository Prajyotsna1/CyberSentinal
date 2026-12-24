package com.example.scamcallmonitor.phone

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.scamcallmonitor.detection.check.*
import com.example.scamcallmonitor.ui.CsColors
import com.example.scamcallmonitor.ui.LocalStrings
import com.example.scamcallmonitor.ui.help.HelpNow
import com.example.scamcallmonitor.ui.help.callHelp

/** No URI from an intent, clipboard, detected message or incoming number can reach this path. */
internal fun dialIntent(digits: String): Intent {
    require(dialable(digits))
    return Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", digits, null))
}

@Composable
internal fun PhoneScreen(s: PhoneStrings, openPhone: (Intent) -> Boolean) {
    val strings = LocalStrings.current
    val scope = rememberCoroutineScope()
    val phone = remember(scope) { PracticePhone(scope) }
    DisposableEffect(phone) { onDispose { phone.registry.clear() } }
    val calls by phone.registry.calls.collectAsState()
    var help by remember { mutableStateOf(false) }
    val context = LocalContext.current
    Text(strings.callHelp.note, color = CsColors.TextSecondary)
    if (calls.isEmpty()) {
        Button(onClick = phone::incoming, modifier = Modifier.fillMaxWidth()) { Text(s.incoming) }
        var chooseSim by remember { mutableStateOf(false) }
        OutlinedButton(onClick = { chooseSim = !chooseSim }, modifier = Modifier.fillMaxWidth()) { Text(s.outgoing) }
        if (chooseSim) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for (slot in 1..2) {
                    Button(onClick = { phone.outgoing(slot) }, modifier = Modifier.weight(1f)) { Text("SIM $slot") }
                }
            }
        }
        HorizontalDivider()
        var digits by remember { mutableStateOf("") }
        var failed by remember { mutableStateOf(false) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(digits.ifEmpty { s.dialPad }, Modifier.weight(1f), fontSize = 22.sp)
            TextButton(onClick = { digits = digits.dropLast(1) }, enabled = digits.isNotEmpty()) { Text(strings.delete) }
        }
        Pad(inCall = false) { key ->
            val next = digits + key
            if (next == "+" || dialable(next)) digits = next
            failed = false
        }
        OutlinedButton(enabled = dialable(digits), modifier = Modifier.fillMaxWidth(), onClick = {
            if (dialable(digits)) failed = !openPhone(dialIntent(digits))
        }) { Text(s.open) }
        if (failed) Text(s.unavailable, color = CsColors.Warn)
    } else {
        Text(strings.demoBanner, color = CsColors.Accent, fontWeight = FontWeight.Bold)
        for (call in calls.sortedByDescending { it.state.phase == Phase.RINGING }) key(call.id) {
            LineControls(call, phone, s)
        }
        if (calls.singleOrNull()?.state?.phase in listOf(Phase.ACTIVE, Phase.HELD)) {
            OutlinedButton(onClick = phone::incoming) { Text(s.waiting) }
        }
        var withhold by remember { mutableStateOf(false) }
        FilterChip(selected = withhold, onClick = {
            withhold = !withhold
            phone.withholdEnd = withhold
        }, label = { Text(s.timeout) })
    }
    OutlinedButton(onClick = { help = true }) { Text(strings.callHelp.title) }
    if (help) {
        val id = remember { java.util.UUID.randomUUID().toString() }
        var active by remember { mutableStateOf<String?>(id) }
        DisposableEffect(id) { onDispose { active = null } }
        HelpNow(onClose = { active = null; help = false }, duringCall = true, open = {
            ActionPolicy.allows(Effect.OPEN_HELP_DESTINATION, Source.MANUAL, id, active,
                userGesture = true, consent = help) && it.open(context)
        })
    }
}

@Composable
private fun LineControls(call: CallView, phone: PracticePhone, s: PhoneStrings) {
    val strings = LocalStrings.current
    Card(colors = CardDefaults.cardColors(containerColor = CsColors.Surface)) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val slot = call.state.simSlot?.let { " · SIM $it" }.orEmpty()
            Text(strings.callSimulated + " " + call.id + slot + " · " + s.phase(call.state.phase),
                Modifier.semantics { heading(); liveRegion = LiveRegionMode.Polite }, fontWeight = FontWeight.Bold)
            when (call.request) {
                Request.WAITING -> if (call.state.phase != Phase.DISCONNECTING) Text(s.pending)
                Request.UNCONFIRMED -> Text(s.failed, Modifier.semantics { liveRegion = LiveRegionMode.Assertive }, color = CsColors.Warn)
                Request.FAILED -> Text(s.unavailable)
                else -> Unit
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((action, label) in listOf(Control.ANSWER to s.answer, Control.DECLINE to s.decline,
                    Control.HOLD to s.hold, Control.RESUME to s.resume, Control.END to s.end)) {
                    if (call.permits(action)) {
                        val ending = action == Control.END || action == Control.DECLINE
                        Button(onClick = { phone.registry.tap(call, action) },
                            colors = if (ending) ButtonDefaults.buttonColors(CsColors.DangerStrong, CsColors.OnDanger)
                                else ButtonDefaults.buttonColors()) { Text(label) }
                    }
                }
            }
            if (call.permits(Control.TONE)) {
                var pad by remember { mutableStateOf(false) }
                val audio by phone.audio.collectAsState()
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(audio.muted, { phone.audio.value = audio.copy(muted = !audio.muted) }, { Text(s.mute) })
                    FilterChip(audio.speaker, { phone.audio.value = audio.copy(speaker = !audio.speaker) }, { Text(s.speaker) })
                    FilterChip(pad, { pad = !pad }, { Text(s.dialPad) })
                }
                if (pad) {
                    var sent by remember { mutableIntStateOf(0) }
                    Pad(inCall = true) { if (phone.registry.tap(call, Control.TONE, it)) sent++ }
                    if (sent > 0) Text(s.tone + " · " + sent, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                }
            }
        }
    }
}

@Composable
internal fun Pad(inCall: Boolean, press: (Char) -> Unit) {
    for (row in (if (inCall) "123456789*0#" else "123456789+0 ").chunked(3)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            for (digit in row) {
                if (digit == ' ') Spacer(Modifier.weight(1f))
                else FilledTonalButton(onClick = { press(digit) }, modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                    contentPadding = PaddingValues(4.dp)) { Text(digit.toString(), fontSize = 22.sp) }
            }
        }
    }
}
