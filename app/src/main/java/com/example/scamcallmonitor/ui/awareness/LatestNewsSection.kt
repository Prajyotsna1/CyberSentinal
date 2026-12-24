package com.example.scamcallmonitor.ui.awareness

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    Column(Modifier.fillMaxWidth().background(CsColors.SurfaceRaised, RoundedCornerShape(16.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(heading, Modifier.semantics { heading() }, fontWeight = FontWeight.Bold, color = CsColors.Accent)
        Text(s.check.pin, color = CsColors.TextPrimary)
        Text(s.help.remote.action, color = CsColors.TextPrimary)
        Text(s.help.delivery, color = CsColors.TextSecondary, fontSize = 14.sp)
    }
}
