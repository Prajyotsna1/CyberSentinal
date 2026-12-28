package com.example.scamcallmonitor.ui.history

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.scamcallmonitor.ui.*

/** Each reviewed summary is counted once. Legacy entries don't have an assessment. */
@Composable
internal fun AssessmentBreakdown(total: Int, danger: Int, caution: Int) {
    val s = LocalStrings.current
    val ink = CsColors
    val counts = listOf(danger, caution, total - danger - caution)
    val hues = listOf(ink.Danger, ink.Warn, ink.Accent)
    val labels = listOf(s.check.danger, s.check.caution, s.localized(
        "Other checks", "अन्य जाँचें", "इतर तपासण्या", "Baaki checks"))
    val title = s.localized("App assessments", "ऐप के आकलन", "ॲपची मते", "App ke andaaze")
    BoxWithConstraints(Modifier.fillMaxWidth().glassPanel().padding(18.dp)) {
        val compact = maxWidth < 264.dp || LocalDensity.current.fontScale > 1.35f
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(22.dp)) {
            if (!compact) {
                Box(Modifier.size(102.dp), contentAlignment = Alignment.Center) {
                    IconTile(Icons.Outlined.Shield)
                    Canvas(Modifier.matchParentSize()) {
                        val width = 13.dp.toPx()
                        val origin = Offset(width / 2, width / 2)
                        val bounds = Size(size.width - width, size.height - width)
                        val gap = if (counts.count { it > 0 } > 1) 3f else 0f
                        var start = -90f
                        counts.forEachIndexed { i, count ->
                            val sweep = count * 360f / total
                            val inset = minOf(gap, sweep * .15f)
                            if (count > 0) {
                                val hue = hues[i]
                                drawArc(Brush.verticalGradient(listOf(hue.copy(alpha = .7f), hue)),
                                    start + inset / 2, sweep - inset, false, origin, bounds,
                                    style = Stroke(width))
                            }
                            start += sweep
                        }
                    }
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("$title · $total", style = MaterialTheme.typography.titleMedium)
                counts.forEachIndexed { i, count ->
                    Row(Modifier.semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.size(9.dp).background(hues[i], CircleShape))
                        Text(labels[i], Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
                            color = ink.TextSecondary)
                        Text(count.toString(), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

/** Two documents inside a translucent folder. All layers scale with the device density. */
@Composable
internal fun VaultArtwork() {
    val amber = Color(0xFFB96406)
    val lemon = Color(0xFFFFE98B)
    val edge = Brush.linearGradient(listOf(Color.White, Color.White.copy(.08f), lemon))
    val folder = remember { FolderShape(tabHeight = 20.dp, radius = 20.dp) }
    Box(Modifier.size(212.dp, 176.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.offset(y = 10.dp).size(154.dp, 112.dp)
            .background(Brush.linearGradient(listOf(amber, Color(0xFF6F3000))), folder)
            .border(1.dp, edge, folder))
        Box(Modifier.offset(x = 14.dp, y = (-16).dp).rotate(9f).size(105.dp, 94.dp)
            .background(Brush.linearGradient(listOf(lemon, amber)), RoundedCornerShape(14.dp)))
        Column(Modifier.offset(x = (-8).dp, y = (-13).dp).rotate(-7f).size(114.dp, 106.dp)
            .background(Brush.verticalGradient(listOf(Color.White, Color(0xFFFFD18D))), RoundedCornerShape(14.dp))
            .border(1.dp, edge, RoundedCornerShape(14.dp)).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(44.dp, 6.dp).background(amber.copy(.56f), CircleShape))
            Box(Modifier.size(68.dp, 5.dp).background(amber.copy(.28f), CircleShape))
        }
        Box(Modifier.offset(y = 29.dp).size(166.dp, 84.dp)
            .background(Brush.linearGradient(listOf(Color(0xCCFFF6AD), Color(0xE3FFB61B), amber)), RoundedCornerShape(22.dp))
            .border(1.5.dp, edge, RoundedCornerShape(22.dp)), contentAlignment = Alignment.Center) {
            Box(Modifier.size(50.dp)
                .background(Brush.linearGradient(listOf(Color.White, Color(0xFFFFE6A6))), CircleShape)
                .border(1.dp, edge, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Lock, null, tint = amber)
            }
        }
    }
}
