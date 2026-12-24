package com.example.scamcallmonitor.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.scamcallmonitor.history.IncidentCategory
import com.example.scamcallmonitor.history.ScamIncident
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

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
                    typeName,
                    fontSize = 16.sp, fontWeight = FontWeight.Bold, color = CsColors.TextPrimary,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = CsColors.TextSecondary)
        }
    }
}
