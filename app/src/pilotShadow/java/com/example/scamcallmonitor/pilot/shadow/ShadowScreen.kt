package com.example.scamcallmonitor.pilot.shadow

import android.app.KeyguardManager
import android.view.ViewTreeObserver
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.scamcallmonitor.pilot.*
import com.example.scamcallmonitor.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@Composable
internal fun ShadowScreen(copy: ShadowStrings, again: () -> Unit) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val trial = remember(view) {
        val keyguard = view.context.getSystemService(KeyguardManager::class.java)
        ShadowTrial(scope, { view.isShown && view.hasWindowFocus() }, { keyguard?.isKeyguardLocked == false })
    }
    val policy = trial.policy
    val state by policy.view.collectAsState()
    val client = trial.call.local
    val status by client.status.collectAsState()
    val strings = LocalStrings.current
    val s = remember(strings) { PilotStrings(strings) }
    var playing by remember { mutableStateOf(false) }
    val full = Modifier.fillMaxWidth().heightIn(min = 48.dp)
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { trial.close() }
    DisposableEffect(trial) {
        val listener = ViewTreeObserver.OnWindowFocusChangeListener { focused ->
            if (!focused) policy.cancel()
        }
        val observer = view.viewTreeObserver
        observer.addOnWindowFocusChangeListener(listener)
        onDispose {
            if (observer.isAlive) observer.removeOnWindowFocusChangeListener(listener)
            trial.close()
        }
    }
    if (status.coverage == Coverage.ENDED) {
        Text(s.ended)
        Button(onClick = again, full) { Text(s.again) }
        return
    }
    if (state.phase == Phase.OFF) {
        Text(copy.off)
        Button(onClick = policy::walkthrough, full) { Text(copy.learn) }
        return
    }
    if (state.phase == Phase.WALKTHROUGH) {
        Text(copy.explanation)
        Button(onClick = policy::enable, full) { Text(copy.enable) }
        return
    }
    if (state.warning) {
        ShadowNotice(copy, s, state, policy::tick, trial::keep, trial::close, trial::stop)
    } else {
        Text(copy.simulation, color = CsColors.Accent, fontWeight = FontWeight.Bold)
        if (status.coverage == Coverage.CONSENT && state.phase == Phase.ENABLED) {
            Text(s.disclosure)
            Text(s.script)
            Button(onClick = { scope.launch { trial.call.accept(false) } }, full) { Text(s.agree) }
            OutlinedButton(onClick = trial::stop, full) { Text(s.decline) }
        } else if (status.coverage == Coverage.STOPPED) {
            Text(s.stopped, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            status.loss?.let { Text(s.loss(it), color = CsColors.Warn) }
        } else when (state.phase) {
            Phase.ENABLED -> {
                Text(s.ready)
                Button(onClick = policy::arm, full) { Text(copy.arm) }
            }
            Phase.ARMED -> {
                Text(copy.armed)
                if (playing) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text(s.checking)
                } else {
                    fun play(example: Example) {
                        if (playing) return
                        playing = true
                        scope.launch { try { trial.play(example) } finally { playing = false } }
                    }
                    Button(onClick = { play(Example.TRANSFER) }, full) { Text(s.transfer) }
                    OutlinedButton(onClick = { play(Example.ADVICE) }, full) { Text(s.advice) }
                }
            }
            else -> {
                Text(when (state.phase) {
                    Phase.KEPT -> copy.kept
                    Phase.WOULD_END -> copy.outcome
                    else -> copy.cancelled
                }, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                if (status.warning != null) Text(s.warning, color = CsColors.Danger)
            }
        }
        if (status.coverage == Coverage.CHECKING) {
            OutlinedButton(onClick = trial::stop, full) { Text(s.stop) }
        }
        Button(onClick = trial::close, full, colors = ButtonDefaults.buttonColors(CsColors.DangerStrong, CsColors.OnDanger)) {
            Text(s.end)
        }
    }
    if (state.warning || state.phase == Phase.ARMED) {
        HorizontalDivider()
        TextButton(onClick = { policy.cancel(); trial.call.peer.withdraw() }) { Text(s.withdraw) }
        TextButton(onClick = { policy.cancel(); trial.call.changeRoute() }) { Text(s.route) }
        TextButton(onClick = trial::revoke) { Text(copy.revoke) }
    }
}

private class Presentation {
    var entirelyVisible = false
    var drawn = false
}

/** Count from a rendered warning with all three controls. A clipped panel stays manual. */
@Composable
internal fun ShadowNotice(
    copy: ShadowStrings, s: PilotStrings, state: ShadowView, tick: (Boolean) -> Unit,
    keep: () -> Unit, end: () -> Unit, stop: () -> Unit
) {
    val presentation = remember { Presentation() }
    LaunchedEffect(presentation) {
        while (isActive) {
            withFrameNanos { tick(presentation.drawn && presentation.entirelyVisible) }
            delay(80)
        }
    }
    Column(Modifier.fillMaxWidth().onGloballyPositioned {
        val visible = it.boundsInWindow()
        presentation.entirelyVisible = it.size.height > 0 && visible.height >= it.size.height - 1 &&
            visible.width >= it.size.width - 1
    }.drawWithContent {
        drawContent()
        presentation.drawn = true
    }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Card(colors = CardDefaults.cardColors(containerColor = CsColors.DangerContainer)) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(copy.simulation + " · " + s.warning,
                    Modifier.semantics { liveRegion = LiveRegionMode.Assertive }, color = CsColors.Danger)
                Text(if (state.seconds > 0) copy.countdown(state.seconds) else copy.pending,
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite }, fontWeight = FontWeight.Bold)
            }
        }
        val full = Modifier.fillMaxWidth().heightIn(min = 48.dp)
        Button(onClick = keep, full) { Text(s.keep) }
        Button(onClick = end, full, colors = ButtonDefaults.buttonColors(CsColors.DangerStrong, CsColors.OnDanger)) {
            Text(copy.endNow)
        }
        OutlinedButton(onClick = stop, full) { Text(s.stop) }
    }
}
