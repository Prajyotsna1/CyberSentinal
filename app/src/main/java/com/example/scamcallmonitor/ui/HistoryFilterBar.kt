/*
 * CyberSentinel: History filter bar - date row + scam-type row of pills, and "Clear filters".
 * With no filter selected (the default) the list looks exactly as before.
 */

package com.example.scamcallmonitor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.scamcallmonitor.history.DateRange
import com.example.scamcallmonitor.history.IncidentCategory
import com.example.scamcallmonitor.history.IncidentFilters
import com.example.scamcallmonitor.history.ScamIncident

fun AppStrings.label(c: IncidentCategory): String = when (c) {
    IncidentCategory.COURIER -> catCourier
    IncidentCategory.BANK_KYC -> catBankKyc
    IncidentCategory.FAKE_POLICE -> catFakePolice
    IncidentCategory.LOAN_LOTTERY -> catLoanLottery
    IncidentCategory.JOB_TASK -> catJobTask
    IncidentCategory.INVESTMENT -> catInvestment
    IncidentCategory.OTP_DURING_CALL -> catOtpDuringCall
    IncidentCategory.OTHER -> catOther
}

fun AppStrings.label(r: DateRange): String = when (r) {
    DateRange.ALL -> filterAllTime
    DateRange.TODAY -> filterToday
    DateRange.LAST_7_DAYS -> filter7Days
    DateRange.LAST_30_DAYS -> filter30Days
}

@Composable
fun HistoryFilterBar(
    all: List<ScamIncident>,
    category: IncidentCategory?,
    range: DateRange,
    shownCount: Int,
    onCategory: (IncidentCategory?) -> Unit,
    onRange: (DateRange) -> Unit,
    onClear: () -> Unit
) {
    val s = LocalStrings.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DateRange.entries.forEach { r ->
                FilterPill(s.label(r), selected = range == r) { onRange(r) }
            }
        }
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterPill(s.filterAllTypes, selected = category == null) { onCategory(null) }
            IncidentFilters.categoryCounts(all).forEach { (cat, n) ->
                // Tapping the selected type again clears it.
                FilterPill("${s.label(cat)} · $n", selected = category == cat) {
                    onCategory(if (category == cat) null else cat)
                }
            }
        }
        if (category != null || range != DateRange.ALL) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(s.showingCount(shownCount, all.size), fontSize = 13.sp, color = CsColors.TextSecondary)
                TextButton(onClick = onClear) {
                    Icon(Icons.Outlined.Close, contentDescription = null, tint = CsColors.Accent, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(s.clearFilters, color = CsColors.Accent, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun FilterPill(label: String, selected: Boolean, onClick: () -> Unit) {
    val pill = RoundedCornerShape(50)
    Box(
        modifier = Modifier
            .clip(pill)
            .background(if (selected) CsColors.Accent else CsColors.SurfaceRaised)
            .border(1.dp, if (selected) CsColors.Accent else CsColors.Outline, pill)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .defaultMinSize(minHeight = 40.dp)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) CsColors.OnAccent else CsColors.TextPrimary,
            maxLines = 1
        )
    }
}
