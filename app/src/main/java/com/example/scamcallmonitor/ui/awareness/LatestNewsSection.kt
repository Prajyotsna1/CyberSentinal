package com.example.scamcallmonitor.ui.awareness

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.OfflineBolt
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.scamcallmonitor.ui.*
import com.example.scamcallmonitor.ui.help.help

/** Bundled reminders from the same localized material as the checker. No remote feed or cache. */
@Composable
fun LatestNewsSection() {
    val s = LocalStrings.current
    val heading = when (s) {
        AppStrings.HI -> "धोखाधड़ी से बचाव · ऑफ़लाइन"
        AppStrings.MR -> "फसवणूक टाळा · ऑफलाइन"
        AppStrings.HINGLISH -> "Scam se bachaav · Offline"
        else -> "Scam advisories · Offline"
    }
    Column(Modifier.fillMaxWidth().glassPanel(CsColors.Safe).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionTitle(heading, Icons.Outlined.OfflineBolt, CsColors.Safe)
        listOf(s.check.pin, s.help.remote.action, s.help.delivery).forEachIndexed { index, text ->
            if (index > 0) HorizontalDivider(color = CsColors.Divider)
            Text(text, color = CsColors.TextSecondary, style = MaterialTheme.typography.bodyLarge)
        }
    }
}
