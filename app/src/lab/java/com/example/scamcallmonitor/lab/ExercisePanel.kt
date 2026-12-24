package com.example.scamcallmonitor.lab

import android.os.SystemClock
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.scamcallmonitor.detection.check.Level
import com.example.scamcallmonitor.detection.check.Kind
import com.example.scamcallmonitor.ui.*
import com.example.scamcallmonitor.ui.help.help
import kotlinx.coroutines.*

/** A foreground-only exercise. No session, action or consent is restored after recreation. */
internal class ExercisePanel(private val scope: CoroutineScope) : CallPreview {
    private val engine = CallExercise(scope, SystemClock::elapsedRealtime)
    private var id = 0L
    private var mine by mutableStateOf(false)
    private var theirs by mutableStateOf(false)
    private var scenario by mutableStateOf(Scenario.DEMAND)
    private var route by mutableStateOf(Route.EARPIECE)
    private var audio by mutableStateOf(false)
    private var timed by mutableStateOf(false)
    private var timer: Job? = null
    private var probe by mutableStateOf<RouteProbe?>(null)
    override var showOnHome by mutableStateOf(false)
        private set

    override fun stop() {
        timer?.cancel()
        timer = null
        engine.stop()
        mine = false
        theirs = false
        probe = null
        showOnHome = false
    }

    private fun start(open: () -> Unit) {
        val checked = probe ?: return
        if (!mine || !theirs || showOnHome || checked.failure(route) != null) return
        val kind = if (scenario == Scenario.MISSED) Eligibility.MISSED else Eligibility.ACTIVE
        engine.start(++id, kind, mine, theirs, route, checked)
        showOnHome = true
        if (timed && engine.state.value.phase == Phase.ACTIVE) startClock(id)
        open()
    }

    private fun startClock(session: Long) {
        timer = scope.launch {
            val start = SystemClock.elapsedRealtime()
            for (second in 1L..47) {
                delay((start + second * 1000 - SystemClock.elapsedRealtime()).coerceAtLeast(0))
                if (session != id || engine.state.value.phase != Phase.ACTIVE) break
                if (second == 31L || second == 47L) next(session)
                else engine.tick(session, second * 1000)
            }
        }
    }

    private fun next(session: Long) {
        if (session != id || engine.state.value.phase != Phase.ACTIVE) return
        if (engine.state.value.elapsedMs >= 31_000) return engine.finish(session, 47_000)
        if (scenario == Scenario.OVERLAP) {
            engine.tick(session, 31_000)
            engine.start(++id, Eligibility.ACTIVE, true, true, route, probe ?: return)
            return
        }
        val advice = scenario == Scenario.ADVICE
        val segment = when {
            audio -> Segment(0, 31_000 * 16L, Decoder.WHISPER, "", clip = if (advice) Clip.ADVICE else Clip.DEMAND)
            advice -> Segment.vosk(0, 31_000 * 16L, """{"text":"$ADVICE"}""")
                ?: return engine.limit(session, Interruption.DECODER)
            else -> Segment(0, 31_000 * 16L, Decoder.WHISPER, DEMAND)
        }
        engine.offer(session, segment)
        if (scenario == Scenario.DRAIN) engine.finish(session, 31_000)
    }

    private fun interrupt(session: Long, reason: Interruption) {
        val checked = probe ?: return
        val first = if (engine.state.value.elapsedMs >= 31_000) 31_000 * 16L else 0L
        fun segment(index: Int, text: String) = Segment(first + index * 1600, first + (index + 1) * 1600, Decoder.VOSK, text)
        when (reason) {
            Interruption.WITHDRAWN -> {
                if (id != session) return
                mine = false
                theirs = false
                engine.limit(session, reason)
            }
            Interruption.GAP -> engine.offer(session, segment(1, ADVICE))
            Interruption.SILENCE -> repeat(2) { engine.offer(session, segment(it, "")) }
            Interruption.DELAY -> repeat(CallExercise.CAPACITY + 1) { engine.offer(session, segment(it, ADVICE)) }
            Interruption.ROUTE -> engine.verify(session, Route.entries[(route.ordinal + 1) % Route.entries.size], checked)
            Interruption.OVERLAP -> engine.limit(session, reason)
            else -> engine.verify(session, route, when (reason) {
                Interruption.ALERTS -> checked.copy(alerts = false)
                Interruption.BRIDGE -> checked.copy(bridge = false)
                Interruption.DECODER -> checked.copy(decoder = false)
                Interruption.PACK -> checked.copy(pack = false)
                Interruption.DETECTOR -> checked.copy(detector = false)
                Interruption.ACCESS -> checked.copy(access = false)
                Interruption.SERVICE -> checked.copy(service = false)
                Interruption.ONE_SIDED -> checked.copy(far = "")
            })
        }
    }

    @Composable override fun Setup(open: () -> Unit) {
        val s = LocalStrings.current
        val copy = remember(s) { ExerciseStrings(s) }
        val state by engine.state.collectAsState()
        Frame {
            Text(copy.title, Modifier.semantics { heading() }, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(copy.explanation, color = CsColors.TextSecondary)
            if (showOnHome) {
                Text(copy.status(state), color = CsColors.Accent, fontWeight = FontWeight.Bold)
                Action(s.navHome, primary = true, click = open)
                Stop(copy, state.phase, id)
            } else {
                LaunchedEffect(route, mine, theirs, audio) {
                    probe = null
                    if (mine && theirs) probe = FixtureSpeech.check(route, audio)
                }
                ChoiceRow(Scenario.entries, scenario, copy::name) {
                    scenario = it
                    if (it == Scenario.MISSED || it == Scenario.OVERLAP) audio = false
                }
                Text(copy.audioRoute, fontWeight = FontWeight.SemiBold)
                ChoiceRow(Route.entries, route, copy::routeName) { route = it }
                if (scenario != Scenario.MISSED) Consent(copy.timed, timed) { timed = it }
                if (scenario != Scenario.MISSED && scenario != Scenario.OVERLAP) {
                    Consent(copy.audio, audio) { probe = null; audio = it }
                    if (audio) Text(copy.audioHint, color = CsColors.TextSecondary)
                }
                HorizontalDivider()
                Consent(copy.mine, mine) { mine = it }
                Consent(copy.theirs, theirs) { theirs = it }
                val checked = probe?.takeIf { it.route == route && mine && theirs }
                val failed = checked?.failure(route)
                val status = when {
                    checked == null && mine && theirs -> copy.checking
                    checked == null -> copy.setup
                    failed != null -> copy.problem(failed)
                    else -> copy.ready
                }
                Text(status, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = CsColors.Accent)
                if (failed != null) Text(copy.remedy, color = CsColors.TextSecondary)
                if (checked != null && failed == null && audio) {
                    Text("“${RouteProbe.NEAR}”  ·  “${RouteProbe.FAR}”", color = CsColors.TextSecondary)
                }
                Button({ start(open) }, enabled = checked != null && failed == null, modifier = button) { Text(copy.start) }
                PreviewHaptics(copy)
            }
        }
    }

    @Composable override fun Home(onHelp: () -> Unit) {
        val session = id
        val s = LocalStrings.current
        val copy = remember(s) { ExerciseStrings(s) }
        val state by engine.state.collectAsState()
        val scroll = rememberScrollState()
        val danger = state.level == Level.DANGER
        LaunchedEffect(state.phase, state.alerts) { scroll.scrollTo(0) }
        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(copy.title, Modifier.semantics { heading() }, color = CsColors.Accent, fontWeight = FontWeight.Bold)
            Frame {
                Text(copy.name(scenario) + " · " + copy.routeName(route), color = CsColors.TextSecondary)
                Text(time(state.elapsedMs), fontSize = 32.sp, fontWeight = FontWeight.Bold, color = CsColors.Accent)
                Text(copy.status(state), Modifier.semantics {
                    heading()
                    liveRegion = if (danger) LiveRegionMode.Assertive else LiveRegionMode.Polite
                }, fontSize = 23.sp, lineHeight = 29.sp, fontWeight = FontWeight.Bold,
                    color = if (danger) CsColors.Danger else CsColors.TextPrimary)
                if (state.phase == Phase.LIMITED) {
                    Text(copy.stopped, color = CsColors.Warn)
                    Text(copy.retry, color = CsColors.TextSecondary)
                }
                if (state.phase == Phase.ACTIVE && state.elapsedMs >= 31_000) {
                    if (audio) Text(copy.soundSource, color = CsColors.TextSecondary)
                    else Text(if (scenario == Scenario.ADVICE) copy.advice else copy.request)
                    state.warning?.let { warning ->
                        val reason = if (Kind.BYPASS_WARNING in warning.kinds && Kind.SEND_MONEY in warning.kinds)
                            copy.warning
                        else s.reasonText(warning.reason, Kind.GIVE_CODE in warning.kinds || Kind.GIVE_PIN in warning.kinds)
                        if (reason != null) Text(reason, color = if (danger) CsColors.Danger else CsColors.Warn)
                    }
                    if (state.level == Level.NO_CLEAR_WARNING) Text(s.checkSafeBody)
                    if (danger || state.level == Level.CAUTION) {
                        TextButton({ engine.dismiss(session) }) { Text(copy.dismiss) }
                    }
                }
                Text("${copy.gaps} · ${state.gaps}     ${copy.alerts} · ${state.alerts}", color = CsColors.TextSecondary)
                if (timed) state.lastAlertMs?.let {
                    Text(copy.warningTime + " · " + time(it), color = CsColors.Accent)
                }
                if (state.pending > 0) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (state.phase == Phase.ACTIVE) {
                    if (timed) {
                        LinearProgressIndicator(progress = { state.elapsedMs / 47_000f }, modifier = Modifier.fillMaxWidth())
                        Text(copy.timeline, color = CsColors.TextSecondary)
                    } else Action(if (state.elapsedMs < 31_000) copy.next else copy.finish, primary = true) { next(session) }
                    val request = state.endRequest
                    if (request != null) {
                        Text(copy.waiting, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                        Action(copy.confirmEnd) { engine.acknowledge(request, true) }
                        Action(copy.rejectEnd) { engine.acknowledge(request, false) }
                    } else {
                        if (state.useDialler) Text(copy.dialler, color = CsColors.Warn)
                        Action(copy.end) { engine.requestEnd(session, userTap = true) }
                    }
                }
                if (state.phase == Phase.COMPLETE) state.last?.let { result ->
                    Text(copy.verdict(result.level), fontWeight = FontWeight.Bold)
                    ExerciseQr(copy, result)
                }
                Stop(copy, state.phase, session)
            }
            Action(s.help.title, click = onHelp)
            if (state.phase == Phase.ACTIVE) {
                Action(copy.changeRoute) { interrupt(session, Interruption.ROUTE) }
                var expanded by remember { mutableStateOf(false) }
                Action(copy.faults) { expanded = !expanded }
                if (expanded) {
                    Interruption.entries.filterNot { it in listOf(Interruption.ROUTE, Interruption.OVERLAP, Interruption.WITHDRAWN) }
                        .forEach { fault -> Action(copy.problem(fault)) { interrupt(session, fault) } }
                }
            }
            Text(copy.explanation, color = CsColors.TextSecondary)
        }
    }

    @Composable override fun History() {
        val state by engine.state.collectAsState()
        val result = state.last ?: return
        val copy = ExerciseStrings(LocalStrings.current)
        Frame {
            Text(copy.title, color = CsColors.Accent, fontWeight = FontWeight.Bold)
            Text(copy.temporary)
            Text(time(result.elapsedMs) + " · " + copy.verdict(result.level))
            if (result.gaps > 0) Text("${copy.gaps} · ${result.gaps}", color = CsColors.Warn)
            TextButton(engine::forgetResult) { Text(LocalStrings.current.clear) }
        }
    }

    @Composable private fun PreviewHaptics(copy: ExerciseStrings) {
        val view = LocalView.current
        val s = LocalStrings.current
        var unavailable by remember { mutableStateOf(false) }
        Text(copy.preview, fontWeight = FontWeight.SemiBold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((label, effect) in listOf(s.check.caution to HapticFeedbackConstants.CLOCK_TICK,
                s.check.danger to HapticFeedbackConstants.REJECT)) {
                OutlinedButton({ unavailable = !view.performHapticFeedback(effect) },
                    modifier = Modifier.heightIn(min = 48.dp)) { Text(label) }
            }
        }
        if (unavailable) Text(copy.unavailable, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    }

    @Composable private fun Stop(copy: ExerciseStrings, phase: Phase, session: Long) {
        if (phase == Phase.ACTIVE || phase == Phase.DRAINING) {
            Action(copy.withdraw) { interrupt(session, Interruption.WITHDRAWN) }
        }
        Action(copy.stop, click = ::stop)
    }

    private fun time(ms: Long) = (ms / 60_000).toString().padStart(2, '0') + ":" +
        (ms / 1000 % 60).toString().padStart(2, '0')
    private val button = Modifier.fillMaxWidth().heightIn(min = 48.dp)

    @Composable private fun Action(label: String, primary: Boolean = false, click: () -> Unit) {
        if (primary) Button(click, modifier = button) { Text(label) }
        else OutlinedButton(click, modifier = button) { Text(label) }
    }

    @Composable private fun <T> ChoiceRow(choices: List<T>, current: T, name: (T) -> String, select: (T) -> Unit) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            choices.forEach { option ->
                FilterChip(current == option, { select(option) }, label = { Text(name(option)) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = CsColors.Accent,
                        selectedLabelColor = CsColors.OnAccent, labelColor = CsColors.TextPrimary),
                    modifier = Modifier.heightIn(min = 48.dp))
            }
        }
    }

    @Composable private fun Consent(label: String, value: Boolean, change: (Boolean) -> Unit) {
        Row(Modifier.fillMaxWidth().toggleable(value, role = Role.Checkbox, onValueChange = change)
            .heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(value, null)
            Text(label, Modifier.padding(start = 10.dp))
        }
    }

    @Composable private fun Frame(content: @Composable ColumnScope.() -> Unit) {
        Card(Modifier.fillMaxWidth(), border = BorderStroke(1.dp, CsColors.Outline),
            colors = CardDefaults.cardColors(containerColor = CsColors.Surface)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
        }
    }
}
