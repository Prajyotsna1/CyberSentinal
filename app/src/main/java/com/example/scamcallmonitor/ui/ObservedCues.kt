package com.example.scamcallmonitor.ui

import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.scamcallmonitor.detection.check.*
import com.example.scamcallmonitor.ui.history.SummaryStrings

private class CueLabels(private val s: AppStrings) {
    private fun local(en: String, hi: String, mr: String, hinglish: String) = when (s) {
        AppStrings.HI -> hi
        AppStrings.MR -> mr
        AppStrings.HINGLISH -> hinglish
        else -> en
    }
    val show = local("Show observed cues", "संकेत देखें", "संकेत पाहा", "Sanket dekhein")
    val hide = local("Hide observed cues", "संकेत छिपाएँ", "संकेत लपवा", "Sanket chhupaayein")
    val reason = local("Used in this warning", "चेतावनी का आधार", "इशाऱ्याचे कारण", "Warning ki wajah")
    fun stage(stage: Stage) = when (stage) {
        Stage.HOOK -> local("Opening", "शुरुआत", "सुरुवात", "Shuruaat")
        Stage.AUTHORITY -> local("Authority", "अधिकार", "अधिकार", "Adhikaar")
        Stage.PRESSURE -> local("Pressure", "दबाव", "दबाव", "Dabaav")
        Stage.ISOLATION -> local("Isolation", "अलगाव", "एकटे पाडणे", "Alag karna")
        Stage.DEMAND -> local("Demand", "माँग", "मागणी", "Maang")
    }
}

/** Input order within each item, even when stages appear out of order. Only fixed labels. */
@Composable
internal fun ObservedCues(state: CheckState, sources: List<String>) {
    val rows = remember(state.items) {
        state.items.flatMapIndexed { index, item ->
            item.facts.filter { fact ->
                item.limitation == null && fact.confirmed && fact.itemId == item.id &&
                    fact.source == item.source && fact.kind != Kind.MESSAGE
            }.sortedBy { it.range?.first ?: 0 }.map { index to it }
        }
    }
    if (rows.isEmpty()) return
    val s = LocalStrings.current
    val labels = remember(s) { CueLabels(s) }
    val copy = remember(s) { SummaryStrings(s) }
    var expanded by remember(state.id) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().glassPanel(radius = 22.dp)
        .padding(horizontal = 12.dp)) {
        CheckTextButton(onClick = { expanded = !expanded }) {
            Icon(Icons.Outlined.Timeline, null, Modifier.size(21.dp))
            Spacer(Modifier.width(10.dp))
            Text(if (expanded) labels.hide else labels.show, Modifier.weight(1f))
            Icon(if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null)
        }
        if (expanded) {
            val decision = state.decision
            rows.forEachIndexed { position, (index, fact) ->
                val decisive = fact.id in decision.factIds &&
                    decision.level in setOf(Level.CAUTION, Level.DANGER)
                HorizontalDivider()
                Column(Modifier.fillMaxWidth().padding(vertical = 10.dp).semantics(mergeDescendants = true) {},
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(listOfNotNull(copy.first.takeIf { position == 0 }, sources[index]).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall, color = CsColors.TextSecondary)
                    Text(listOfNotNull(fact.stage?.let(labels::stage), copy.label(fact.kind)).joinToString(" · "),
                        color = CsColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                    if (decisive) Text(labels.reason, color = CsColors.Accent, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
