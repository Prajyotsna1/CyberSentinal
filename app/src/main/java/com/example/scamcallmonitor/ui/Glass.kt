package com.example.scamcallmonitor.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.min

// Layered radial lights, adapted from Cue's mesh-gradient welcome screen.
// Shift only during navigation. No idle animation or blur layer over scrolling text.
@Composable
internal fun Modifier.sentinelBackdrop(page: Int = 0): Modifier {
    val colors = CsColors
    val night = colors.dark
    val anchor = animateFloatAsState(listOf(.86f, .17f, .53f, .76f)[page],
        animationSpec = tween(480, easing = FastOutSlowInEasing), label = "Header light")
    val spacing = with(LocalDensity.current) { 10.dp.toPx() }
    val highlights = remember(spacing) {
        Path().apply {
            for (row in 0..14) for (col in -18..18) {
                val falloff = 1f - col * col / 324f - row * row / 225f
                if (falloff <= 0f) continue
                val side = spacing * falloff * if ((row * 7 + col * 3) % 5 == 0) .54f else .32f
                val origin = Offset(spacing * col, spacing * row)
                addRect(Rect(origin, origin + Offset(side, side)))
            }
        }
    }
    return background(colors.Bg).drawWithCache {
        val width = size.width
        val depth = min(440.dp.toPx(), width * 1.2f).coerceAtLeast(1f)
        val x = anchor.value
        fun light(color: Color, centerX: Float, centerY: Float, reach: Float) =
            Brush.radialGradient(listOf(color, color.copy(alpha = 0f)),
                center = Offset(width * centerX, depth * centerY), radius = depth * reach)
        val sky = Brush.verticalGradient(listOf(
            if (night) Color(0xFF201B14) else Color(0xFFFFE8BC), colors.Bg), endY = depth)
        val honey = light(if (night) Color(0xA58C540C) else Color(0x99FFC13A), x, .14f, .68f)
        val dawn = light(if (night) Color(0x4D72471B) else Color(0xB3FFF2D3), 1f - x, -.11f, .55f)
        val mist = light(if (night) Color(0x40F8A416) else Color(0xAAFFA54C), x + .08f, .29f, .48f)
        val base = light(if (night) Color(0x33492D04) else Color(0x75FFE2A2), .68f, size.height / depth + .13f, .58f)
        onDrawBehind {
            drawRect(sky)
            drawRect(honey)
            drawRect(dawn)
            drawRect(mist)
            drawRect(base)
            translate(left = width * x) {
                drawPath(highlights, if (night) Color(0x32FFDF89) else Color(0x75FFFFFF))
            }
        }
    }
}

@Composable
internal fun Modifier.glassPanel(tint: Color = CsColors.Accent, radius: Dp = 24.dp, vivid: Boolean = false): Modifier {
    val shape = RoundedCornerShape(radius)
    val c = CsColors
    val strength = when {
        vivid -> .16f
        c.dark -> .063f
        else -> .052f
    }
    val edge = if (vivid) listOf(Color.White.copy(if (c.dark) .23f else .80f), tint.copy(.15f), tint.copy(.04f))
        else if (c.dark) listOf(Color.White.copy(.19f), tint.copy(.08f), Color.White.copy(.10f))
        else listOf(Color.White, Color.White.copy(.62f), tint.copy(.12f))
    return clip(shape).drawWithCache {
        val shade = Brush.linearGradient(listOf(
            c.Surface.copy(if (c.dark) .82f else .78f), c.Surface.copy(.96f)))
        val glint = Brush.radialGradient(listOf(tint.copy(strength), tint.copy(0f)),
            Offset(size.width * .9f, 0f), radius = size.width.coerceAtLeast(1f) * if (vivid) .71f else .82f)
        val ambient = if (vivid) Brush.radialGradient(listOf(tint.copy(strength * .38f), tint.copy(0f)),
            Offset(30.dp.toPx(), 30.dp.toPx()), 56.dp.toPx()) else null
        onDrawBehind {
            drawRect(shade)
            drawRect(glint)
            ambient?.let { drawRect(it) }
        }
    }.border(1.dp, Brush.linearGradient(edge), shape)
}

@Composable
internal fun Modifier.pressScale(source: MutableInteractionSource): Modifier {
    val down by source.collectIsPressedAsState()
    val scale = animateFloatAsState(if (down) .966f else 1f, spring(.76f, 650f), label = "Touch")
    return graphicsLayer { scaleX = scale.value; scaleY = scale.value }
}

@Composable
internal fun Modifier.primaryFinish(enabled: Boolean = true): Modifier {
    val shape = RoundedCornerShape(26.dp)
    if (!enabled) return clip(shape).background(CsColors.SurfaceRaised)
    val fill = Brush.linearGradient(CsColors.ButtonGradient)
    val edge = Brush.verticalGradient(listOf(Color(0xFFFFF3BB), Color(0x35FFF0AC), Color(0x89FFAA28)))
    return clip(shape).background(fill).border(1.dp, edge, shape)
}

@Composable
internal fun GlowButton(
    label: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null,
    enabled: Boolean = true
) {
    val interaction = remember { MutableInteractionSource() }
    Row(modifier.fillMaxWidth().pressScale(interaction).primaryFinish(enabled)
        .clickable(interactionSource = interaction, indication = LocalIndication.current,
            enabled = enabled, role = Role.Button, onClick = onClick)
        .heightIn(min = 54.dp).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        val ink = if (enabled) CsColors.ButtonInk else CsColors.TextMuted
        if (icon != null) {
            Icon(icon, null, Modifier.size(21.dp), ink)
            Spacer(Modifier.width(9.dp))
        }
        Text(label, style = MaterialTheme.typography.titleMedium, color = ink)
    }
}

@Composable
internal fun GlassSegments(labels: List<String>, selected: Int, role: Role = Role.Tab, onSelect: (Int) -> Unit) {
    val c = CsColors
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val scale = LocalDensity.current.fontScale
        val columns = when {
            scale > 1.48f || maxWidth < 254.dp -> 1
            labels.size == 4 && (scale > 1.05f || maxWidth < 340.dp) -> 2
            else -> labels.size
        }
        val radius = if (columns < labels.size) 22.dp else 30.dp
        FlowRow(Modifier.fillMaxWidth().selectableGroup()
            .background(c.SurfaceRaised.copy(.82f), RoundedCornerShape(radius))
            .border(1.dp, c.Outline.copy(.18f), RoundedCornerShape(radius)).padding(4.dp),
            maxItemsInEachRow = columns, itemVerticalAlignment = Alignment.CenterVertically) {
            labels.forEachIndexed { index, label ->
                val active = index == selected
                val source = remember { MutableInteractionSource() }
                val fill by androidx.compose.animation.animateColorAsState(
                    if (active) c.Accent else c.Accent.copy(0f), tween(180), label = "Selection")
                Box(Modifier.weight(1f).pressScale(source).clip(RoundedCornerShape(radius))
                    .background(fill)
                    .selectable(selected = active, role = role, interactionSource = source,
                        indication = LocalIndication.current, onClick = { onSelect(index) })
                    .heightIn(min = 48.dp).padding(horizontal = 6.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center) {
                    Text(label, Modifier.fillMaxWidth(), color = if (active) c.OnAccent else c.TextSecondary,
                        style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
                }
            }
        }
    }
}
