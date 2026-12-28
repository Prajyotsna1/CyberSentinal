/*
 * CyberSentinel: folder-shaped incident card (History).
 *
 * A folder outline (tab top-left holding the scam type) on the dark surface, with a soft radial
 * glow of the scam-type colour from the top-right corner and a border that fades from that colour
 * to the neutral outline. One fixed layout for every card so the grid reads systematically.
 */

package com.example.scamcallmonitor.ui.history

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.scamcallmonitor.history.IncidentCategory
import com.example.scamcallmonitor.ui.CsColors
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

val TAB_HEIGHT: Dp = 26.dp

/** Folder outline: a tab on the top-left that slopes down into the body. */
class FolderShape(
    private val tabWidthFraction: Float = 0.58f,
    private val tabHeight: Dp = TAB_HEIGHT,
    private val radius: Dp = 18.dp
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val r = with(density) { radius.toPx() }
        val th = with(density) { tabHeight.toPx() }
        val tr = r * 0.7f                       // tab corner radius
        val tabEnd = size.width * tabWidthFraction
        val slope = th * 1.1f                   // horizontal length of the sloped tab edge
        val path = Path().apply {
            moveTo(0f, tr)
            quadraticTo(0f, 0f, tr, 0f)
            lineTo(tabEnd - slope, 0f)
            cubicTo(tabEnd - slope * 0.45f, 0f, tabEnd - slope * 0.55f, th, tabEnd, th)
            lineTo(size.width - r, th)
            quadraticTo(size.width, th, size.width, th + r)
            lineTo(size.width, size.height - r)
            quadraticTo(size.width, size.height, size.width - r, size.height)
            lineTo(r, size.height)
            quadraticTo(0f, size.height, 0f, size.height - r)
            close()
        }
        return Outline.Generic(path)
    }
}

@Composable
fun IncidentCategory.hue(): Color = when (this) {
    IncidentCategory.FAKE_POLICE -> CsColors.CatFakePolice
    IncidentCategory.COURIER -> CsColors.CatCourier
    IncidentCategory.BANK_KYC -> CsColors.CatBankKyc
    IncidentCategory.LOAN_LOTTERY -> CsColors.CatLoanLottery
    IncidentCategory.JOB_TASK -> CsColors.CatJobTask
    IncidentCategory.INVESTMENT -> CsColors.CatInvestment
    IncidentCategory.OTP_DURING_CALL -> CsColors.CatOtpDuringCall
    IncidentCategory.OTHER -> CsColors.CatOther
}

/**
 * The folder surface: outline, corner glow and fading border. [tabLabel] sits in the tab;
 * [content] fills the body below it.
 */
@Composable
fun FolderSurface(
    hue: Color,
    tabLabel: String,
    modifier: Modifier = Modifier,
    glowStrength: Float = 0.34f,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = remember { FolderShape() }
    Box(
        modifier = modifier
            .clip(shape)
            .background(CsColors.Surface)
            .drawBehind {
                drawRect(
                    Brush.radialGradient(
                        colors = listOf(hue.copy(alpha = glowStrength), Color.Transparent),
                        center = Offset(size.width, 0f),
                        radius = size.width * 0.95f
                    )
                )
            }
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    colors = listOf(hue.copy(alpha = 0.9f), CsColors.Outline, CsColors.Outline),
                    start = Offset(Float.POSITIVE_INFINITY, 0f),
                    end = Offset(0f, Float.POSITIVE_INFINITY)
                ),
                shape = shape
            )
    ) {
        Text(
            text = tabLabel,
            color = hue,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth(0.5f)
                .padding(start = 14.dp, top = 5.dp)
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = TAB_HEIGHT)
                .padding(14.dp),
            content = content
        )
    }
}

/** Thin risk bar in the card's hue with the percentage on the right. */
@Composable
fun RiskBar(score: Int, hue: Color, label: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(CsColors.Divider)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(score.coerceIn(0, 100) / 100f)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(hue)
            )
        }
        Text(
            text = "$label $score%",
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = CsColors.TextPrimary,
            modifier = Modifier.align(Alignment.End)
        )
    }
}

/** Small rounded label (call length, repeat-caller badge). */
@Composable
fun Pill(text: String, color: Color = CsColors.TextSecondary, background: Color = CsColors.SurfaceRaised) {
    Text(
        text = text,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        color = color,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(background)
            .padding(horizontal = 10.dp, vertical = 5.dp)
    )
}

/** Swipe left past 40% of the width to delete; otherwise the card springs back. */
@Composable
fun SwipeToDelete(onDelete: () -> Unit, content: @Composable BoxScope.() -> Unit) {
    val scope = rememberCoroutineScope()
    val offset = remember { Animatable(0f) }
    var width by remember { mutableIntStateOf(1) }
    Box(
        modifier = Modifier
            .onSizeChanged { width = it.width }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        scope.launch {
                            if (offset.value < -width * 0.4f) {
                                offset.animateTo(-width * 1.2f)
                                onDelete()
                            } else {
                                offset.animateTo(0f)
                            }
                        }
                    },
                    onDragCancel = { scope.launch { offset.animateTo(0f) } },
                    onHorizontalDrag = { change, drag ->
                        change.consume()
                        scope.launch { offset.snapTo((offset.value + drag).coerceIn(-width * 1.2f, 0f)) }
                    }
                )
            }
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .padding(top = TAB_HEIGHT)
                .clip(RoundedCornerShape(18.dp))
                .background(CsColors.DangerContainer),
            contentAlignment = Alignment.CenterEnd
        ) {
            Icon(
                Icons.Outlined.Delete,
                contentDescription = null,
                tint = CsColors.Danger,
                modifier = Modifier.padding(end = 18.dp).size(24.dp)
            )
        }
        Box(modifier = Modifier.offset { IntOffset(offset.value.roundToInt(), 0) }, content = content)
    }
}
