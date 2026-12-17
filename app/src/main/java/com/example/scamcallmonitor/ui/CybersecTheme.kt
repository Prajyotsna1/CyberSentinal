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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Saffron design tokens - the ONLY colours screens may use (no inline hex in screens).
 * Warm near-black ground, one saffron brand accent, and severity colours that differ in
 * lightness as well as hue. All text pairs meet WCAG 4.5:1 on their surfaces.
 */
object CsColors {
    // Surfaces (back to front)
    val Bg = Color(0xFF14110F)
    val Surface = Color(0xFF1E1A17)
    val SurfaceRaised = Color(0xFF28221D)
    val Outline = Color(0xFF3A332D)
    val Divider = Color(0xFF2C2621)

    // Text
    val TextPrimary = Color(0xFFFFF7ED)
    val TextSecondary = Color(0xFFD6CEC4)
    val TextMuted = Color(0xFFA89E92)

    // Brand accent (saffron) and the text that sits on it
    val Accent = Color(0xFFF59E0B)
    val OnAccent = Color(0xFF14110F)
    val AccentContainer = Color(0xFF3A2A0E)

    // Severity
    val Safe = Color(0xFF4ADE80)
    val SafeContainer = Color(0xFF15291C)
    val Warn = Color(0xFFFB923C)
    val WarnContainer = Color(0xFF3A2412)
    val Danger = Color(0xFFF87171)
    val DangerStrong = Color(0xFFDC2626)
    val OnDanger = Color(0xFFFFFFFF)
    val DangerContainer = Color(0xFF3A1714)

    // Scam-type hues (History folder cards: soft corner glow + edge). Each passes 4.5:1 on Surface
    // for the tab label; they differ in lightness as well as hue.
    val CatFakePolice = Color(0xFFF2555A)
    val CatCourier = Color(0xFFF5A524)
    val CatBankKyc = Color(0xFF5B9BFF)
    val CatLoanLottery = Color(0xFFB79CFF)
    val CatJobTask = Color(0xFF2DD4BF)
    val CatInvestment = Color(0xFFF472B6)
    val CatOtpDuringCall = Color(0xFF38D4F0)
    val CatOther = Color(0xFFB4B4BC)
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
    val SurfaceElevated = CsColors.SurfaceRaised
    val BorderSubtle = CsColors.Outline
    val BorderActive = CsColors.Accent.copy(alpha = 0.6f)

    // Legacy names kept for existing call sites; all map onto the Saffron tokens.
    val CyanAccent = CsColors.Accent
    val GreenSafe = CsColors.Safe
    val RedThreat = CsColors.Danger
    val RedThreatBg = CsColors.DangerContainer
    val RedThreatBorder = CsColors.Danger.copy(alpha = 0.5f)
    val AmberWarning = CsColors.Warn
    val PurpleGemini = CsColors.Accent
    val BlueStream = CsColors.Accent

    val TextPrimary = CsColors.TextPrimary
    val TextSecondary = CsColors.TextSecondary
    val TextMuted = CsColors.TextMuted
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
            .background(if (enabled) backgroundColor else CsColors.Surface)
            .border(borderWidth, if (enabled) borderColor else CsColors.Divider, shape)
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
                .background(CsColors.Outline)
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
                .background(if (isActive) activeColor else CsColors.TextMuted, CircleShape)
        )
    }
}

/**
 * Bottom navigation: icon over label, saffron for the selected tab. Labels follow the app language.
 */
@Composable
fun CyberBottomBar(
    selectedTab: Int,
    onTabSelected: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val s = LocalStrings.current
    Column(modifier = modifier.fillMaxWidth().background(CsColors.Bg)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(CsColors.Divider))
        Row(
            modifier = Modifier.fillMaxWidth().height(68.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            CyberNavItem(Icons.Outlined.Shield, s.navHome, selectedTab == 0) { onTabSelected(0) }
            CyberNavItem(Icons.Outlined.History, s.navHistory, selectedTab == 1) { onTabSelected(1) }
            CyberNavItem(Icons.Outlined.Lightbulb, s.navTips, selectedTab == 2) { onTabSelected(2) }
            CyberNavItem(Icons.Outlined.Settings, s.navSystem, selectedTab == 3) { onTabSelected(3) }
        }
    }
}

@Composable
fun RowScope.CyberNavItem(
    icon: ImageVector,
    title: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val tint = if (isSelected) CsColors.Accent else CsColors.TextMuted
    Column(
        modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(3.dp))
        Text(
            text = title,
            fontSize = 12.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            color = tint,
            maxLines = 1
        )
    }
}
