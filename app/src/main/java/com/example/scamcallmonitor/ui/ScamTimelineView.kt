package com.example.scamcallmonitor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.scamcallmonitor.detection.ScamTimeline
import com.example.scamcallmonitor.detection.TimelineEvent
import com.example.scamcallmonitor.detection.TimelineSeverity

@Composable
fun TimelineSeverity.color(): Color = when (this) {
    TimelineSeverity.SUSPICIOUS -> CsColors.Accent
    TimelineSeverity.WARNING -> CsColors.Warn
    TimelineSeverity.HIGH_RISK -> CsColors.Danger
    TimelineSeverity.CRITICAL -> CsColors.DangerStrong
}

/**
 * "How the scam developed": one row per moment a new warning sign appeared, then the final
 * assessment. Used on Home during a call and in a call log's detail.
 */
@Composable
fun ScamTimelineSection(
    events: List<TimelineEvent>,
    scamType: String,
    isScam: Boolean,
    modifier: Modifier = Modifier
) {
    if (events.isEmpty()) return
    val s = LocalStrings.current
    val det = s.det
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(det.timelineTitle, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = CsColors.TextPrimary)
            Text(det.timelineSub, fontSize = 12.sp, lineHeight = 16.sp, color = CsColors.TextMuted)
        }
        Column {
            events.forEachIndexed { i, e -> TimelineRow(e, index = i + 1, isLast = i == events.lastIndex) }
        }
        FinalAssessment(events.size, scamType, isScam)
    }
}

@Composable
private fun TimelineRow(e: TimelineEvent, index: Int, isLast: Boolean) {
    val det = LocalStrings.current.det
    val color = e.severity.color()
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        // Numbered dot with a connector down to the next event.
        Column(Modifier.width(28.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier.size(24.dp).background(color.copy(alpha = 0.18f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text("$index", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = color)
            }
            if (!isLast) Box(Modifier.width(2.dp).weight(1f).background(CsColors.Outline))
        }
        Spacer(Modifier.width(10.dp))
        Column(
            Modifier.weight(1f).padding(bottom = if (isLast) 0.dp else 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    ScamTimeline.formatOffset(e.offsetMs),
                    fontSize = 12.sp, fontFamily = FontFamily.Monospace, color = CsColors.TextMuted
                )
                Text(
                    det.eventTitle(e.category),
                    fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold,
                    color = CsColors.TextPrimary, modifier = Modifier.weight(1f)
                )
            }
            Text(
                "“${e.quote}”",
                fontSize = 14.sp, lineHeight = 19.sp, fontStyle = FontStyle.Italic, color = CsColors.TextSecondary
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    det.severity(e.severity),
                    fontSize = 12.sp, fontWeight = FontWeight.Bold, color = color,
                    modifier = Modifier
                        .background(color.copy(alpha = 0.14f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                )
                if (e.alsoCategories.isNotEmpty()) {
                    Text(
                        "+ " + e.alsoCategories.joinToString(", ") { det.eventTitle(it) },
                        fontSize = 12.sp, lineHeight = 16.sp, color = CsColors.TextMuted, modifier = Modifier.weight(1f)
                    )
                }
            }
            if (e.linked) Text(det.linkedNote, fontSize = 12.sp, lineHeight = 16.sp, color = CsColors.Warn)
        }
    }
}

@Composable
private fun FinalAssessment(eventCount: Int, scamType: String, isScam: Boolean) {
    val det = LocalStrings.current.det
    Column(
        Modifier
            .fillMaxWidth()
            .background(CsColors.SurfaceRaised, RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(det.finalAssessment, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = CsColors.TextPrimary)
        if (scamType.isNotBlank()) AssessmentLine(det.likelyCategory, scamType)
        AssessmentLine(det.evidence, det.evidenceCount(eventCount))
        AssessmentLine(
            det.recommendedAction,
            if (isScam) det.actionHangUp else det.actionCaution,
            valueColor = if (isScam) CsColors.Danger else CsColors.Warn
        )
    }
}

@Composable
private fun AssessmentLine(label: String, value: String, valueColor: Color = CsColors.TextPrimary) {
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(label, fontSize = 12.sp, color = CsColors.TextMuted)
        Text(value, fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.Medium, color = valueColor)
    }
}
