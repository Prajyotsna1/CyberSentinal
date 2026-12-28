package com.example.scamcallmonitor.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.unit.dp
import com.example.scamcallmonitor.state.DemoScenario
import com.example.scamcallmonitor.ui.suiss.*

@Composable
internal fun DemoMenu(expanded: Boolean, expand: (Boolean) -> Unit, scripts: DemoScripts, grouped: Boolean = true, play: (DemoScenario) -> Unit) {
    val s = LocalStrings.current
    val angle by animateFloatAsState(if (expanded) 180f else 0f, label = "Demo menu")
    Surface(shape = if (grouped) RoundedCornerShape(8.dp, 8.dp, 24.dp, 24.dp) else RoundedCornerShape(22.dp), color = CsColors.Surface) {
        Collapsible(expanded, expand) {
            CollapsibleTrigger(Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    IconTile(Icons.Outlined.PlayCircleOutline, CsColors.Accent)
                    Text(s.demoTitle, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    Icon(Icons.Outlined.ExpandMore, null, Modifier.size(20.dp).rotate(angle), tint = CsColors.TextMuted)
                }
            }
            CollapsibleContent {
                Text(s.demoSubtitle, Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodyMedium, color = CsColors.TextSecondary)
                DemoScenario.entries.forEach { scenario ->
                    val (icon, info) = when (scenario) {
                        DemoScenario.COURIER -> Icons.Outlined.LocalShipping to s.demoCourierSub
                        DemoScenario.BANK -> Icons.Outlined.AccountBalance to s.demoKycSub
                        DemoScenario.POLICE -> Icons.Outlined.Gavel to s.demoArrestSub
                        DemoScenario.ADVICE -> Icons.Outlined.Info to scripts.adviceSub
                    }
                    HorizontalDivider(Modifier.padding(start = 58.dp))
                    ActionRow(scripts.title(scenario), icon, CsColors.TextSecondary,
                        subtitle = info,
                        trailing = Icons.Outlined.PlayArrow) { play(scenario) }
                }
            }
        }
    }
}
