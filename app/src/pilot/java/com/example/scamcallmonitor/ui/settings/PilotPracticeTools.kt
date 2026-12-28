package com.example.scamcallmonitor.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.scamcallmonitor.detection.check.*
import com.example.scamcallmonitor.pilot.*
import com.example.scamcallmonitor.ui.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@Composable
internal fun PilotPracticeTools() {
    val strings = LocalStrings.current
    val s = remember(strings) { PilotStrings(strings) }
    PreviewPanel(s.title, s.note) {
        val scope = rememberCoroutineScope()
        var call by remember { mutableStateOf(FixtureCall(scope)) }
        key(call) { PilotScreen(call, s) { call = FixtureCall(scope) } }
    }
}

@Composable
private fun PilotScreen(call: FixtureCall, s: PilotStrings, again: () -> Unit) {
    val strings = LocalStrings.current
    val scope = rememberCoroutineScope()
    val client = call.local
    DisposableEffect(client) { onDispose { client.end() } }
    val state by client.status.collectAsState()
    var speech by remember { mutableStateOf(false) }
    var running by remember { mutableStateOf<Job?>(null) }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        running?.cancel()
        client.end()
    }
    val busy = running != null || state.pending > 0
    fun start(block: suspend () -> Unit) {
        if (running != null) return
        running = scope.launch(start = kotlinx.coroutines.CoroutineStart.LAZY) {
            try { block() } finally { running = null }
        }
        running?.start()
    }
    Text(strings.demoBanner, color = CsColors.Accent, fontWeight = FontWeight.Bold)
    when (state.coverage) {
        Coverage.INVITED -> Unit
        Coverage.CONSENT -> {
            Text(s.note)
            Text(s.disclosure)
            FilterChip(selected = speech, onClick = { speech = !speech }, label = { Text(s.speech) }, enabled = !busy)
            if (!speech) Text(s.script, color = CsColors.TextSecondary)
            if (busy) Text(s.checking)
            Button(onClick = { start { call.accept(speech) } }, enabled = !busy,
                modifier = Modifier.fillMaxWidth()) { Text(s.agree) }
            OutlinedButton(onClick = { running?.cancel(); client.withdraw() }, modifier = Modifier.fillMaxWidth()) {
                Text(s.decline)
            }
        }
        Coverage.CHECKING -> {
            LaunchedEffect(client) {
                while (isActive) {
                    delay(1_000)
                    client.tick()
                    call.peer.tick()
                }
            }
            state.warning?.let { w ->
                val danger = w.level == Level.DANGER
                Card(colors = CardDefaults.cardColors(containerColor = if (danger) CsColors.DangerContainer else CsColors.WarnContainer)) {
                    Column(Modifier.fillMaxWidth().padding(14.dp).semantics(mergeDescendants = true) {
                        liveRegion = LiveRegionMode.Assertive
                    }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(if (danger) strings.check.danger else strings.check.caution, fontWeight = FontWeight.Bold,
                            color = if (danger) CsColors.Danger else CsColors.Warn)
                        Text(if (Kind.SEND_MONEY in w.demands && w.bypassWarning) s.warning
                            else strings.reasonText(w.reason, Kind.GIVE_CODE in w.demands).orEmpty())
                    }
                }
                Button(onClick = client::keep, modifier = Modifier.fillMaxWidth()) { Text(s.keep) }
            }
            Text(s.ready + " · " + s.count + " " + state.alerts,
                Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            Text(if (speech) s.speech else s.script, color = CsColors.TextSecondary)
            if (busy) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(s.checking)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { start { call.replay(Example.TRANSFER) } }, enabled = !busy) { Text(s.transfer) }
                OutlinedButton(onClick = { start { call.replay(Example.ADVICE) } }, enabled = !busy) { Text(s.advice) }
            }
            OutlinedButton(onClick = { running?.cancel(); client.withdraw() }, modifier = Modifier.fillMaxWidth()) {
                Text(s.stop)
            }
        }
        Coverage.STOPPED -> {
            LaunchedEffect(call) { running?.cancel() }
            Text(s.stopped, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, fontWeight = FontWeight.Bold)
            state.loss?.let { Text(s.loss(it), color = CsColors.Warn) }
        }
        Coverage.ENDED -> {
            Text(s.ended)
            if (state.alerts > 0) Text(s.count + " · " + state.alerts)
            Button(onClick = again, modifier = Modifier.fillMaxWidth()) { Text(s.again) }
        }
    }
    if (state.coverage != Coverage.ENDED) {
        Button(onClick = { running?.cancel(); client.end() }, modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(CsColors.DangerStrong, CsColors.OnDanger)) { Text(s.end) }
    }
    if (state.coverage == Coverage.CHECKING) {
        HorizontalDivider()
        TextButton(onClick = call.peer::withdraw) { Text(s.withdraw) }
        TextButton(onClick = call::changeRoute) { Text(s.route) }
    }
}
