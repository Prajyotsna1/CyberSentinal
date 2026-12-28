package com.example.scamcallmonitor.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.scamcallmonitor.detection.check.Level
import com.example.scamcallmonitor.state.*

@Composable
internal fun DemoConversation(state: UiMonitorState, player: DemoPlayer, scripts: DemoScripts) {
    val scenario = state.scenario ?: return
    val check = state.check ?: return
    val s = LocalStrings.current
    BackHandler { player.stop() }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(Modifier.fillMaxWidth().glassPanel(vivid = true).padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionTitle(scripts.title(scenario), Icons.Outlined.PhoneInTalk)
            Text(s.demoBanner, color = CsColors.Warn, style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold)
            val length = remember(scripts, scenario) { scripts.lines(scenario).size * DemoPlayer.LINE_SECONDS }
            val playback = animateFloatAsState((state.elapsedSeconds.toFloat() / length).coerceIn(0f, 1f),
                tween(380), label = "Demo progress")
            LinearProgressIndicator(progress = { playback.value }, modifier = Modifier.fillMaxWidth(),
                color = CsColors.Accent, trackColor = CsColors.Divider)
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                itemVerticalAlignment = Alignment.CenterVertically) {
                Text((if (state.finished) scripts.complete else s.callSimulated) + " · " + clock(state.elapsedSeconds),
                    style = MaterialTheme.typography.bodyMedium, color = CsColors.TextSecondary)
                FilledTonalButton(onClick = player::stop, modifier = Modifier.heightIn(min = 48.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(CsColors.DangerContainer, CsColors.Danger)) {
                    Icon(Icons.Outlined.StopCircle, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(s.endDemo)
                }
            }
        }
        // Don't give reassurance halfway through the script.
        if (state.finished || check.decision.level in setOf(Level.CAUTION, Level.DANGER)) {
            val labels = check.items.map { item ->
                val second = (item.facts.firstOrNull()?.atMs ?: 0).toInt() / 1000
                s.speakerCaller + " · " + clock(second)
            }
            DecisionPanel(check, labels)
            ObservedCues(check, labels)
        }
        FlowRow(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically) {
            Text(scripts.transcript, style = MaterialTheme.typography.titleMedium)
            if (state.transcriptHistory.isNotEmpty()) {
                CheckTextButton(player::clearTranscript) { Text(s.clear) }
            }
        }
        state.transcriptHistory.forEach { line ->
            key(line.second) {
                val caller = line.speaker == Speaker.CALLER
                val arrival = remember { Animatable(0f) }
                LaunchedEffect(Unit) { arrival.animateTo(1f, spring(.82f, 420f)) }
                val shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp,
                    bottomStart = if (caller) 6.dp else 22.dp, bottomEnd = if (caller) 22.dp else 6.dp)
                Column(Modifier.fillMaxWidth().graphicsLayer {
                    alpha = arrival.value
                    translationY = 16.dp.toPx() * (1f - arrival.value)
                }.semantics(mergeDescendants = true) {},
                    horizontalAlignment = if (caller) Alignment.Start else Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text((if (caller) s.speakerCaller else s.speakerYou) + " · " + clock(line.second),
                        Modifier.padding(horizontal = 6.dp), style = MaterialTheme.typography.labelMedium,
                        color = CsColors.TextSecondary)
                    val fill = if (caller) listOf(CsColors.SurfaceRaised, CsColors.Surface)
                        else listOf(CsColors.Accent, CsColors.Accent.copy(.9f))
                    Box(Modifier.fillMaxWidth(.88f), contentAlignment = if (caller) Alignment.CenterStart else Alignment.CenterEnd) {
                        Text(line.text, Modifier.background(Brush.verticalGradient(fill), shape)
                            .border(1.dp, CsColors.Accent.copy(.18f), shape)
                            .padding(horizontal = 16.dp, vertical = 13.dp),
                            color = if (caller) CsColors.TextPrimary else CsColors.OnAccent)
                    }
                }
            }
        }
    }
}

private fun clock(second: Int) = "00:" + second.toString().padStart(2, '0')
