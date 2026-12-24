package com.example.scamcallmonitor.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
    Card(shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, CsColors.Outline),
        colors = CardDefaults.cardColors(containerColor = CsColors.Surface)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(s.demoBanner, color = CsColors.Warn, fontWeight = FontWeight.Bold)
            Text(scripts.title(scenario), style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                itemVerticalAlignment = Alignment.CenterVertically) {
                Text((if (state.finished) scripts.complete else s.callSimulated) + " · " + clock(state.elapsedSeconds))
                OutlinedButton(onClick = player::stop, modifier = Modifier.heightIn(min = 48.dp)) { Text(s.endDemo) }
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
            HorizontalDivider()
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                itemVerticalAlignment = Alignment.CenterVertically) {
                Text(scripts.transcript, fontWeight = FontWeight.SemiBold)
                if (state.transcriptHistory.isNotEmpty()) {
                    TextButton(onClick = player::clearTranscript, modifier = Modifier.heightIn(min = 48.dp)) { Text(s.clear) }
                }
            }
            state.transcriptHistory.forEach { line ->
                val caller = line.speaker == Speaker.CALLER
                Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
                    horizontalAlignment = if (caller) Alignment.Start else Alignment.End) {
                    Text((if (caller) s.speakerCaller else s.speakerYou) + " · " + clock(line.second),
                        style = MaterialTheme.typography.labelMedium, color = CsColors.TextSecondary)
                    Surface(color = if (caller) CsColors.SurfaceRaised else CsColors.AccentContainer,
                        shape = RoundedCornerShape(12.dp)) {
                        Text(line.text, Modifier.padding(12.dp), color = CsColors.TextPrimary)
                    }
                }
            }
        }
    }
}

private fun clock(second: Int) = "00:" + second.toString().padStart(2, '0')
