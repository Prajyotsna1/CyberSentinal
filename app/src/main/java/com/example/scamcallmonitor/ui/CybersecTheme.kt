package com.example.scamcallmonitor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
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
            modifier = Modifier.fillMaxWidth().heightIn(min = 68.dp).height(IntrinsicSize.Min),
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
            .semantics { selected = isSelected }
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(3.dp))
        Text(
            text = title,
            fontSize = if (LocalDensity.current.fontScale > 1.5f) 10.sp else 12.sp,
            lineHeight = 14.sp,
            textAlign = TextAlign.Center,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            color = tint
        )
    }
}
