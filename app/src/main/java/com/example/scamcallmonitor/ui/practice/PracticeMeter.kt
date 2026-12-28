package com.example.scamcallmonitor.ui.practice

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.School
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.scamcallmonitor.ui.CsColors
import com.example.scamcallmonitor.ui.glassPanel
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
internal fun PracticeMeter(completed: Int, total: Int, animated: State<Float>, copy: PracticeStrings) {
    val dark = CsColors.dark
    Column(
        Modifier.fillMaxWidth().glassPanel(CsColors.Accent, 28.dp)
            .padding(horizontal = 16.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        BoxWithConstraints(
            Modifier.widthIn(max = 260.dp).fillMaxWidth().aspectRatio(2f)
                .semantics { progressBarRangeInfo = ProgressBarRangeInfo(completed.toFloat(), 0f..total.toFloat()) }
                .meterFace(total, animated, dark),
            contentAlignment = Alignment.BottomCenter
        ) {
            // The localized count below remains visible and readable at every type size.
            if (LocalDensity.current.fontScale <= 1.2f && maxWidth >= 236.dp) {
                Text("${(completed * 100f / total).roundToInt()}%", Modifier.clearAndSetSemantics {},
                    style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.SemiBold,
                    fontSize = 38.sp, lineHeight = 44.sp, letterSpacing = (-1.5).sp)
            } else {
                Icon(Icons.Outlined.School, null, Modifier.size(36.dp), tint = CsColors.Accent)
            }
        }
        Text(copy.progress(completed, total), Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
            color = if (completed == total) CsColors.Safe else CsColors.TextPrimary,
            textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
        Text(copy.privacy, Modifier.fillMaxWidth(), color = CsColors.TextSecondary, textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium)
    }
}

// Two facets per completed pair. Read the animation in draw, keeping paths and brushes cached.
private fun Modifier.meterFace(total: Int, animated: State<Float>, dark: Boolean) = drawWithCache {
    val segments = total * 2
    val radius = size.height * .97f
    val inner = radius * .66f
    val halfChord = sin(PI / segments / 2).toFloat()
    val gap = minOf(1.6.dp.toPx(), inner * halfChord / 3f)
    val outerWidth = radius * halfChord - gap
    val innerWidth = inner * halfChord - gap
    val corner = minOf(3.6.dp.toPx(), innerWidth * .75f)
    val facet = Path().apply {
        moveTo(-outerWidth + corner, -radius)
        lineTo(outerWidth - corner, -radius)
        quadraticTo(outerWidth, -radius, outerWidth, -radius + corner)
        lineTo(innerWidth, -inner - corner)
        quadraticTo(innerWidth, -inner, innerWidth - corner, -inner)
        lineTo(-innerWidth + corner, -inner)
        quadraticTo(-innerWidth, -inner, -innerWidth, -inner - corner)
        lineTo(-outerWidth, -radius + corner)
        quadraticTo(-outerWidth, -radius, -outerWidth + corner, -radius)
        close()
    }
    val rim = Brush.linearGradient(
        listOf(Color.White.copy(.85f), Color.White.copy(.08f), Color.White.copy(.52f)),
        Offset(-outerWidth, -radius), Offset(innerWidth, -inner)
    )
    val accent = if (dark) Color(0xFFFF9128) else Color(0xFFDB5B00)
    val honey = if (dark) Color(0xFFFFBB23) else Color(0xFFF69704)
    val sunlight = if (dark) Color(0xFFFFF093) else Color(0xFFFFD02C)
    val fills = List(segments) { index ->
        val t = index.toFloat() / (segments - 1)
        val hue = if (t < .5f) lerp(accent, honey, t * 2f) else lerp(honey, sunlight, t * 2f - 1)
        Brush.verticalGradient(
            0f to lerp(hue, Color.White, .54f), .16f to hue,
            .82f to lerp(hue, Color.Black, .12f), 1f to lerp(hue, Color.White, .3f),
            startY = -radius, endY = -inner
        )
    }
    val unfilled = if (dark) Color(0xFFE6BF75) else Color(0xFFA86710)
    val edge = Stroke(1.dp.toPx())
    val aura = Brush.radialGradient(
        .54f to honey.copy(0f), .84f to honey.copy(.16f), 1f to honey.copy(0f),
        center = Offset(size.width * .5f, size.height), radius = radius * 1.14f
    )
    onDrawBehind {
        val lit = animated.value * 2f
        drawRect(aura)
        translate(size.width / 2, size.height) {
            repeat(segments) { index ->
                rotate(-90f + (index + .5f) * 180f / segments, Offset.Zero) {
                    val amount = (lit - index).coerceIn(0f, 1f)
                    drawPath(facet, unfilled, alpha = .15f)
                    drawPath(facet, fills[index], alpha = .14f + .86f * amount)
                    drawPath(facet, fills[index], style = edge, alpha = .42f)
                    drawPath(facet, rim, style = edge, alpha = .82f + .18f * amount)
                }
            }
        }
    }
}
