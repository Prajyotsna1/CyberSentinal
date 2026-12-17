/*
 * CyberSentinel: Home-screen quick cards shown above the demo scenarios.
 *  - ScamCheckCard: "Is this a scam?" - paste a message / type what the caller said, check offline.
 *  - LastAlertCard: the most recent saved scam alert; tapping opens Call logs.
 */

@file:OptIn(ExperimentalLayoutApi::class)

package com.example.scamcallmonitor.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.GppGood
import androidx.compose.material.icons.outlined.GppMaybe
import androidx.compose.material.icons.outlined.ManageSearch
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.scamcallmonitor.detection.ScamClassifierHolder
import com.example.scamcallmonitor.detection.TextCheckResult
import com.example.scamcallmonitor.detection.TextScamChecker
import com.example.scamcallmonitor.detection.TextVerdict
import com.example.scamcallmonitor.history.IncidentCategory
import com.example.scamcallmonitor.history.ScamIncident
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun ScamCheckCard(modifier: Modifier = Modifier) {
    val s = LocalStrings.current
    val focus = LocalFocusManager.current
    var text by rememberSaveable { mutableStateOf("") }
    var result by remember { mutableStateOf<TextCheckResult?>(null) }

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = CsColors.Surface),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, CsColors.Outline)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Outlined.ManageSearch, contentDescription = null, tint = CsColors.Accent, modifier = Modifier.size(22.dp))
                Column {
                    Text(s.checkTitle, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = CsColors.TextPrimary)
                    Text(s.checkSubtitle, fontSize = 13.sp, color = CsColors.TextSecondary)
                }
            }

            OutlinedTextField(
                value = text,
                onValueChange = { text = it; result = null },
                modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp),
                shape = RoundedCornerShape(12.dp),
                minLines = 3,
                maxLines = 8,
                placeholder = { Text(s.checkHint, color = CsColors.TextMuted, fontSize = 14.sp) },
                trailingIcon = if (text.isNotEmpty()) {
                    {
                        IconButton(onClick = { text = ""; result = null }) {
                            Icon(Icons.Outlined.Close, contentDescription = s.clear, tint = CsColors.TextSecondary)
                        }
                    }
                } else null,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = CsColors.Accent,
                    unfocusedBorderColor = CsColors.Outline,
                    focusedTextColor = CsColors.TextPrimary,
                    unfocusedTextColor = CsColors.TextPrimary,
                    cursorColor = CsColors.Accent
                )
            )

            Button(
                onClick = {
                    focus.clearFocus()
                    result = TextScamChecker.check(text, ScamClassifierHolder.classifier)
                },
                enabled = text.isNotBlank(),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = CsColors.Accent,
                    contentColor = CsColors.Bg,
                    disabledContainerColor = CsColors.Accent.copy(alpha = 0.35f),
                    disabledContentColor = CsColors.Bg.copy(alpha = 0.7f)
                )
            ) {
                Text(s.checkButton, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }

            result?.let { CheckResultBlock(it) }
        }
    }
}

@Composable
private fun CheckResultBlock(r: TextCheckResult) {
    val s = LocalStrings.current
    val (color, container, headline) = when (r.verdict) {
        TextVerdict.SCAM -> Triple(CsColors.Danger, CsColors.DangerContainer, s.checkVerdictScam)
        TextVerdict.SUSPICIOUS -> Triple(CsColors.Warn, CsColors.WarnContainer, s.checkVerdictSuspicious)
        TextVerdict.SAFE -> Triple(CsColors.Safe, CsColors.SafeContainer, s.checkVerdictSafe)
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(container, RoundedCornerShape(12.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(
                if (r.verdict == TextVerdict.SAFE) Icons.Outlined.GppGood else Icons.Outlined.GppMaybe,
                contentDescription = null, tint = color, modifier = Modifier.size(22.dp)
            )
            Text(headline, color = color, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
            if (r.verdict != TextVerdict.SAFE) {
                Text("${r.score}% ${s.risk}", color = color, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
        }
        if (r.verdict == TextVerdict.SAFE) {
            Text(s.checkSafeBody, color = CsColors.TextPrimary, fontSize = 13.sp, lineHeight = 18.sp)
        } else {
            val category = IncidentCategory.of(r.tactic)
            val typeName = if (category == IncidentCategory.OTHER) r.tactic else s.label(category)
            if (typeName.isNotBlank()) {
                Text("${s.scamTypeLabel}: $typeName", color = CsColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            }
            if (r.explanation.isNotBlank()) {
                Text(r.explanation, color = CsColors.TextSecondary, fontSize = 13.sp, lineHeight = 18.sp)
            }
            if (r.reasons.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    r.reasons.forEach { reason ->
                        Text(
                            reason,
                            color = color,
                            fontSize = 12.sp,
                            modifier = Modifier
                                .background(color.copy(alpha = 0.12f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
            Text(s.protectiveAdvice, color = CsColors.Warn, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 18.sp)
        }
    }
}

@Composable
fun LastAlertCard(incident: ScamIncident, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val s = LocalStrings.current
    val language by AppLanguageState.language.collectAsState()
    val locale = language.locale
    val whenText = remember(incident.timestampMs, locale, s) {
        val zdt = Instant.ofEpochMilli(incident.timestampMs).atZone(ZoneId.systemDefault())
        val today = LocalDate.now()
        val day = when (zdt.toLocalDate()) {
            today -> s.dayToday
            today.minusDays(1) -> s.dayYesterday
            else -> zdt.format(DateTimeFormatter.ofPattern("d MMM", locale))
        }
        "$day, ${zdt.format(DateTimeFormatter.ofPattern("h:mm a", locale))}"
    }
    val category = IncidentCategory.of(incident.scamType)
    val typeName = if (category == IncidentCategory.OTHER) incident.scamType else s.label(category)
    val color = Severity.from(incident.scamScore).color

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = CsColors.Surface),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, CsColors.Outline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = s.navHistory, onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(Modifier.size(10.dp).background(color, CircleShape))
            Column(Modifier.weight(1f)) {
                Text("${s.lastAlert} · $whenText", fontSize = 12.sp, color = CsColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "$typeName · ${incident.scamScore}% ${s.risk}",
                    fontSize = 16.sp, fontWeight = FontWeight.Bold, color = CsColors.TextPrimary,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = CsColors.TextSecondary)
        }
    }
}
