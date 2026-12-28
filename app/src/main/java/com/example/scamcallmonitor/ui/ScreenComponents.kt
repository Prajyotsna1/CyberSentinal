package com.example.scamcallmonitor.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp

@Composable
internal fun ScreenTitle(title: String, subtitle: String? = null) {
    Column(Modifier.fillMaxWidth().padding(start = 4.dp, top = 10.dp, bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineLarge,
            color = CsColors.TextPrimary)
        subtitle?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = CsColors.TextSecondary) }
    }
}

@Composable
internal fun IconTile(icon: ImageVector, tint: Color = CsColors.Accent) {
    val top = Color.White.copy(if (CsColors.dark) .28f else .92f)
    val face = Brush.linearGradient(listOf(tint.copy(.2f), tint.copy(.055f), tint.copy(.14f)))
    val rim = Brush.verticalGradient(listOf(top, tint.copy(.07f), tint.copy(.18f)))
    Box(Modifier.size(42.dp).background(face, CircleShape).border(1.dp, rim, CircleShape),
        contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(22.dp), tint)
    }
}

@Composable
internal fun SectionTitle(title: String, icon: ImageVector, tint: Color = CsColors.Accent) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        IconTile(icon, tint)
        Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleMedium,
            color = CsColors.TextPrimary)
    }
}

@Composable
internal fun ActionRow(
    label: String, icon: ImageVector, tint: Color, modifier: Modifier = Modifier,
    subtitle: String? = null, index: Int = 0, count: Int = 1, compact: Boolean = false,
    trailing: ImageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
    onClick: () -> Unit
) {
    val top = if (index == 0) 24.dp else 8.dp
    val bottom = if (index == count - 1) 24.dp else 8.dp
    val source = remember { MutableInteractionSource() }
    Row(modifier.fillMaxWidth().pressScale(source)
        .clip(RoundedCornerShape(top, top, bottom, bottom))
        .background(Brush.horizontalGradient(listOf(CsColors.Surface.copy(.96f), CsColors.Surface.copy(.8f))))
        .clickable(source, LocalIndication.current, role = Role.Button, onClick = onClick)
        .heightIn(min = if (compact) 56.dp else 66.dp).padding(horizontal = 14.dp, vertical = if (compact) 7.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        IconTile(icon, tint)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.titleMedium, color = CsColors.TextPrimary)
            subtitle?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = CsColors.TextSecondary) }
        }
        Icon(trailing, null, Modifier.size(20.dp), tint = CsColors.TextMuted)
    }
}

@Composable
internal fun RowScope.QuickAction(label: String, icon: ImageVector, tint: Color, onClick: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    Row(Modifier.weight(1f).fillMaxHeight().pressScale(press).glassPanel(tint, 22.dp)
        .clickable(press, LocalIndication.current, role = Role.Button, onClick = onClick)
        .heightIn(min = 62.dp).padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        IconTile(icon, tint)
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
    }
}
