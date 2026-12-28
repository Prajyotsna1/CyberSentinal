package com.example.scamcallmonitor.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

private data class Destination(val label: String, val outline: ImageVector, val filled: ImageVector)

@Composable
private fun destinations(): List<Destination> {
    val s = LocalStrings.current
    return listOf(
        Destination(s.navHome, Icons.Outlined.Home, Icons.Rounded.Home),
        Destination(s.navHistory, Icons.Outlined.BookmarkBorder, Icons.Rounded.Bookmark),
        Destination(s.navTips, Icons.Outlined.Lightbulb, Icons.Rounded.Lightbulb),
        Destination(s.navSystem, Icons.Outlined.Settings, Icons.Rounded.Settings)
    )
}

@Composable
private fun Destination.Item(selected: Boolean, active: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val tone by animateColorAsState(if (active) CsColors.Accent else CsColors.TextSecondary, tween(160), label = "Tab ink")
    val zoom = animateFloatAsState(if (active) 1.09f else 1f, spring(.48f, 480f), label = "Tab icon")
    Column(modifier.pressScale(source).clip(RoundedCornerShape(26.dp))
        .selectable(selected, role = Role.Tab, interactionSource = source,
            indication = LocalIndication.current, onClick = onClick)
        .heightIn(min = 56.dp).padding(vertical = 6.dp, horizontal = 2.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(if (active) filled else outline, null,
            Modifier.size(22.dp).graphicsLayer { scaleX = zoom.value; scaleY = zoom.value }, tone)
        Text(label, Modifier.fillMaxWidth(), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium,
            fontSize = 12.sp, lineHeight = 16.sp, color = tone,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium)
    }
}

// Cue's stretching pill. Reserve extra space for the longer Saved checks label.
// Preview while scrubbing and commit only on release, so passing over a tab cannot discard a draft.
private val stops = listOf(0f, .226f, .548f, .755f, 1f)

@Composable
fun CyberBottomBar(selectedTab: Int, onTabSelected: (Int) -> Unit, modifier: Modifier = Modifier) {
    val tabs = destinations()
    val feedback = LocalHapticFeedback.current
    val select by rememberUpdatedState(onTabSelected)
    val c = CsColors
    BoxWithConstraints(modifier.fillMaxWidth()
        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
        .padding(horizontal = 14.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
        val twoRows = LocalDensity.current.fontScale > 1.48f || maxWidth < 276.dp
        if (twoRows) {
            FlowRow(Modifier.fillMaxWidth().glassPanel().selectableGroup().padding(4.dp), maxItemsInEachRow = 2) {
                tabs.forEachIndexed { i, tab ->
                    val active = selectedTab == i
                    tab.Item(active, active, Modifier.weight(1f)
                        .background(if (active) c.AccentContainer else Color.Transparent, RoundedCornerShape(22.dp))
                    ) { select(i) }
                }
            }
            return@BoxWithConstraints
        }

        var dragging by remember { mutableIntStateOf(-1) }
        val target = if (dragging >= 0) dragging else selectedTab
        val fast = animateFloatAsState(target.toFloat(), spring(.8f, 660f), label = "Pill front")
        val slow = animateFloatAsState(target.toFloat(), spring(.82f, 255f), label = "Pill tail")
        val night = c.dark
        val fill = if (night) listOf(Color(0xFF58421D), Color(0xFF392C16))
            else listOf(Color(0xFFFFF2CD), Color(0xFFFFDF80))
        fun edge(value: Float, end: Int): Float {
            val x = value.coerceIn(0f, tabs.lastIndex.toFloat())
            val i = min(x.toInt(), tabs.lastIndex - 1)
            val from = stops[i + end]
            return from + (stops[i + end + 1] - from) * (x - i)
        }
        Row(Modifier.fillMaxWidth().glassPanel(radius = 36.dp)
            .border(1.dp, Brush.verticalGradient(listOf(c.Accent.copy(.24f), c.Accent.copy(0f))), RoundedCornerShape(36.dp))
            .selectableGroup().padding(5.dp)
            .pointerInput(feedback) {
                fun preview(x: Float) {
                    val index = stops.indexOfLast { it <= x / size.width }.coerceIn(tabs.indices)
                    if (dragging != index) {
                        dragging = index
                        feedback.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }
                }
                detectHorizontalDragGestures(
                    onDragStart = { preview(it.x) },
                    onDragEnd = { if (dragging >= 0) select(dragging); dragging = -1 },
                    onDragCancel = { dragging = -1 }
                ) { change, _ -> change.consume(); preview(change.position.x) }
            }
            .drawWithCache {
                val brush = Brush.verticalGradient(fill)
                onDrawBehind {
                    val left = edge(min(fast.value, slow.value), 0) * size.width
                    val right = edge(max(fast.value, slow.value), 1) * size.width
                    val inset = abs(fast.value - slow.value).coerceAtMost(1f) * 3.dp.toPx()
                    val start = Offset(left, inset)
                    val extent = Size(right - left, size.height - 2 * inset)
                    val radius = CornerRadius(28.dp.toPx())
                    drawRoundRect(brush, start, extent, radius)
                    drawRoundRect(c.Accent.copy(.16f), start, extent, radius, style = Stroke(1.dp.toPx()))
                }
            }, verticalAlignment = Alignment.CenterVertically) {
            tabs.forEachIndexed { index, tab ->
                tab.Item(selectedTab == index, target == index, Modifier.weight(stops[index + 1] - stops[index])) {
                    if (selectedTab != index) feedback.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    select(index)
                }
            }
        }
    }
}

@Composable
internal fun CyberRail(selectedTab: Int, onTabSelected: (Int) -> Unit) {
    Column(Modifier.width(116.dp).fillMaxHeight().verticalScroll(rememberScrollState())
        .padding(horizontal = 8.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.Center) {
        Column(Modifier.fillMaxWidth().glassPanel().selectableGroup().padding(5.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            destinations().forEachIndexed { i, tab ->
                val active = selectedTab == i
                tab.Item(active, active, Modifier.fillMaxWidth().background(
                    if (active) CsColors.AccentContainer else Color.Transparent, RoundedCornerShape(20.dp))
                ) { onTabSelected(i) }
            }
        }
    }
}
