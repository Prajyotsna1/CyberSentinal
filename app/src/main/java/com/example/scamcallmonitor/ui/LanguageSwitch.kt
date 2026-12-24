/*
 * CyberSentinel: हिं / EN / मरा / Hing segmented language switch.
 */

package com.example.scamcallmonitor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.scamcallmonitor.alerts.AlertLanguage

private val SWITCH_ORDER = listOf(AlertLanguage.HINDI, AlertLanguage.ENGLISH, AlertLanguage.MARATHI, AlertLanguage.HINGLISH)

@Composable
fun LanguageSwitch(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val current by AppLanguageState.language.collectAsState()
    val pill = RoundedCornerShape(25.dp)

    FlowRow(
        modifier = modifier
            .clip(pill)
            .background(CsColors.SurfaceRaised)
            .padding(3.dp)
            .selectableGroup()
            .semantics { contentDescription = LocalStringsLabel },
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        SWITCH_ORDER.forEach { lang ->
            val selected = lang == current
            Box(
                modifier = Modifier
                    .clip(pill)
                    .background(if (selected) CsColors.Accent else Color.Transparent)
                    .selectable(
                        selected = selected,
                        role = Role.Tab,
                        onClick = { AppLanguageState.set(context, lang) }
                    )
                    .semantics { contentDescription = lang.displayName }
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .padding(horizontal = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = lang.shortLabel,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) CsColors.OnAccent else CsColors.TextSecondary
                )
            }
        }
    }
}

private const val LocalStringsLabel = "Language / भाषा"
