/*
 * ScamCallMonitor: Minimalist Cybersec Tech UI Components
 * Deep OLED stealth palette, refined tech borders, glowing neon telemetry, and sleek rounded buttons.
 */

package com.example.scamcallmonitor.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.vector.ImageVector

object CsColors {
    val Bg = Color(0xFF0B0E13)
    val Surface = Color(0xFF141922)
    val Outline = Color(0xFF2A3140)
    val TextPrimary = Color(0xFFE8EAED)
    val TextSecondary = Color(0xFFA6ADBB) // raised contrast vs old grey
    val Accent = Color(0xFF22D3EE)        // the only non-severity accent
    val Safe = Color(0xFF22C55E)
    val Warn = Color(0xFFF59E0B)
    val Danger = Color(0xFFEF4444)
}

enum class Severity(val label: String, val color: Color) {
    LOW("Low", CsColors.Safe),
    MEDIUM("Medium", CsColors.Warn),
    HIGH("High", CsColors.Danger),
    CRITICAL("Critical", CsColors.Danger);

    companion object {
        fun from(score: Int) = when {
            score >= 90 -> CRITICAL
            score >= 70 -> HIGH
            score >= 40 -> MEDIUM
            else -> LOW
        }
    }
}

object CyberColors {
    val Background = CsColors.Bg
    val SurfaceCard = CsColors.Surface
    val SurfaceElevated = Color(0xFF1B222E)
    val BorderSubtle = CsColors.Outline
    val BorderActive = Color(0xFF384358)

    val CyanAccent = CsColors.Accent
    val GreenSafe = CsColors.Safe
    val RedThreat = CsColors.Danger
    val RedThreatBg = Color(0xFF261014)
    val RedThreatBorder = Color(0xFF5E2028)
    val AmberWarning = CsColors.Warn
    val PurpleGemini = Color(0xFFB388FF)
    val BlueStream = Color(0xFF38BDF8)

    val TextPrimary = CsColors.TextPrimary
    val TextSecondary = CsColors.TextSecondary
    val TextMuted = Color(0xFF717B90)
}

/**
 * Sleek Minimalist Tech Card with subtle border and crisp corners.
 */
@Composable
fun CyberCard(
    modifier: Modifier = Modifier,
    backgroundColor: Color = CyberColors.SurfaceCard,
    borderColor: Color = CyberColors.BorderSubtle,
    borderWidth: Dp = 1.dp,
    shape: Shape = RoundedCornerShape(14.dp),
    contentPadding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = backgroundColor),
        shape = shape,
        border = BorderStroke(borderWidth, borderColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding),
            content = content
        )
    }
}

/**
 * Refined Cybersec Button with rounded corners, sleek borders, and subtle elevation.
 */
@Composable
fun CyberButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    backgroundColor: Color = CyberColors.SurfaceElevated,
    contentColor: Color = CyberColors.TextPrimary,
    borderColor: Color = CyberColors.BorderSubtle,
    borderWidth: Dp = 1.dp,
    shape: Shape = RoundedCornerShape(10.dp),
    contentPadding: PaddingValues = PaddingValues(horizontal = 14.dp, vertical = 9.dp),
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit
) {
    Box(
        modifier = modifier
            .clip(shape)
            .background(if (enabled) backgroundColor else Color(0xFF181A22))
            .border(borderWidth, if (enabled) borderColor else Color(0xFF22242D), shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(contentPadding),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            content = content
        )
    }
}

/**
 * Minimalist Tech Chip / Badge.
 */
@Composable
fun CyberBadge(
    text: String,
    backgroundColor: Color = CyberColors.SurfaceElevated,
    textColor: Color = CyberColors.CyanAccent,
    borderColor: Color = CyberColors.BorderSubtle,
    modifier: Modifier = Modifier,
    fontSize: Int = 11
) {
    Box(
        modifier = modifier
            .background(backgroundColor, RoundedCornerShape(6.dp))
            .border(1.dp, borderColor, RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            fontSize = fontSize.sp,
            fontWeight = FontWeight.Bold,
            color = textColor,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 0.3.sp,
            maxLines = 1,
            softWrap = false
        )
    }
}

/**
 * Refined Glowing Threat Meter (0-100%).
 */
@Composable
fun CyberThreatMeter(
    score: Int,
    urgency: String,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "THREAT RISK ASSESSMENT",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = CyberColors.TextSecondary,
                letterSpacing = 0.5.sp
            )
            val badgeColor = when {
                score >= 70 -> CyberColors.RedThreat
                score >= 40 -> CyberColors.AmberWarning
                else -> CyberColors.GreenSafe
            }
            CyberBadge(
                text = "$score% RISK • $urgency",
                backgroundColor = badgeColor.copy(alpha = 0.15f),
                textColor = badgeColor,
                borderColor = badgeColor.copy(alpha = 0.5f)
            )
        }

        // Sleek Gradient Progress Track
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(Color(0xFF1A1C24))
                .border(1.dp, CyberColors.BorderSubtle, RoundedCornerShape(4.dp))
        ) {
            val fraction = (score / 100f).coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .height(8.dp)
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                CyberColors.GreenSafe,
                                CyberColors.AmberWarning,
                                CyberColors.RedThreat
                            )
                        )
                    )
            )
        }
    }
}

/**
 * Minimalist Pulsing Radar / Orb.
 */
@Composable
fun CyberPulsingOrb(
    isActive: Boolean,
    activeColor: Color = CyberColors.GreenSafe,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "cyber_pulse")
    val scale by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.3f,
        animationSpec = infiniteRepeatable(
            animation = tween(800),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )

    Box(
        modifier = modifier.size(14.dp),
        contentAlignment = Alignment.Center
    ) {
        if (isActive) {
            Box(
                modifier = Modifier
                    .size((12 * scale).dp)
                    .background(activeColor.copy(alpha = 0.35f), CircleShape)
            )
        }
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(if (isActive) activeColor else Color(0xFF555A6E), CircleShape)
        )
    }
}

/**
 * Minimalist Cybersec Bottom Navigation Bar.
 */
@Composable
fun CyberBottomBar(
    selectedTab: Int,
    onTabSelected: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(CsColors.Bg)
            .border(BorderStroke(1.dp, CsColors.Outline))
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            CyberNavItem(
                icon = Icons.Outlined.Shield,
                title = "Live Defense",
                isSelected = selectedTab == 0,
                onClick = { onTabSelected(0) }
            )
            CyberNavItem(
                icon = Icons.Outlined.History,
                title = "Threat Log",
                isSelected = selectedTab == 1,
                onClick = { onTabSelected(1) }
            )
            CyberNavItem(
                icon = Icons.Outlined.Settings,
                title = "System Core",
                isSelected = selectedTab == 2,
                onClick = { onTabSelected(2) }
            )
        }
    }
}

@Composable
fun CyberNavItem(
    icon: ImageVector,
    title: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val tint = if (isSelected) CsColors.Accent else CsColors.TextSecondary
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (isSelected) Color(0xFF142233) else Color.Transparent)
            .border(
                1.dp,
                if (isSelected) CsColors.Accent.copy(alpha = 0.5f) else Color.Transparent,
                RoundedCornerShape(8.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = title,
                fontSize = 12.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                color = tint,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

