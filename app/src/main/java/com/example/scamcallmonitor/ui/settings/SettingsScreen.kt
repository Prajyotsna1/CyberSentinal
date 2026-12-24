package com.example.scamcallmonitor.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.OfflineBolt
import androidx.compose.material.icons.outlined.PhoneInTalk
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.scamcallmonitor.ui.AppStrings
import com.example.scamcallmonitor.state.TestStatus
import com.example.scamcallmonitor.ui.CsColors
import com.example.scamcallmonitor.ui.LanguageSwitch
import com.example.scamcallmonitor.ui.LocalStrings
import com.example.scamcallmonitor.ui.help.help

@Composable
internal fun MonitoringSettings(
    status: TestStatus,
    onConsent: (Boolean) -> Unit,
    useSettings: Boolean,
    setupAvailable: Boolean = true,
    testControls: @Composable () -> Unit = {},
    protection: (@Composable () -> Unit)? = null,
    requestPhone: () -> Unit
) {
    val strings = LocalStrings.current
    val s = strings.help
    val off = status == TestStatus.OFF
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Text(strings.navSystem, Modifier.semantics { heading() }, fontSize = 25.sp, fontWeight = FontWeight.Bold)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(Icons.Outlined.OfflineBolt, null, tint = CsColors.Accent)
            Text(s.manual, color = CsColors.TextSecondary)
        }
        if (protection != null) protection() else Card(shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, CsColors.Outline),
            colors = CardDefaults.cardColors(containerColor = CsColors.Surface)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Outlined.PhoneInTalk, null, tint = CsColors.Accent)
                    Text(if (setupAvailable) s.testTitle else strings.statusCaption, Modifier.semantics { heading() }, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                }
                Text(if (off) s.off else s.setup, Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, color = CsColors.Accent)
                if (setupAvailable) {
                    Text(s.consent, color = CsColors.TextSecondary)
                    if (!off) {
                        HorizontalDivider()
                        Text(s.phone, fontWeight = FontWeight.SemiBold)
                        Text(when (status) {
                            TestStatus.NEEDS_PERMISSION -> s.missing
                            TestStatus.NO_VERIFIED_AUDIO -> s.granted
                            else -> s.unavailable
                        }, color = CsColors.TextSecondary)
                        if (status == TestStatus.NEEDS_PERMISSION) {
                            Button(onClick = requestPhone, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                                Text(if (useSettings) s.settings else s.allow)
                            }
                        }
                    }
                    OutlinedButton(onClick = { onConsent(off) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text(if (off) s.enable else s.stop)
                    }
                } else {
                    Text(when (strings) {
                        AppStrings.HI -> "इस संस्करण में कॉल की निगरानी नहीं होती।"
                        AppStrings.MR -> "या आवृत्तीत कॉलचे निरीक्षण केले जात नाही."
                        AppStrings.HINGLISH -> "Is version mein call monitoring band hai."
                        else -> "Standard does not monitor calls or request phone access."
                    }, color = CsColors.TextSecondary)
                }
            }
        }
        testControls()
        com.example.scamcallmonitor.ui.AccountSettings()
        HorizontalDivider()
        FlowRow(
            Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Outlined.Translate, null, tint = CsColors.Accent)
                Text(strings.languageLabel, fontWeight = FontWeight.SemiBold)
            }
            LanguageSwitch()
        }
        com.example.scamcallmonitor.media.PackControls()
        DataControls()
    }
}
