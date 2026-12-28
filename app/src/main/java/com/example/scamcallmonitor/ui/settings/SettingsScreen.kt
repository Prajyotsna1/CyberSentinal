package com.example.scamcallmonitor.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PhoneInTalk
import androidx.compose.material.icons.outlined.PhoneDisabled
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
import com.example.scamcallmonitor.state.TestStatus
import com.example.scamcallmonitor.ui.*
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
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        ScreenTitle(strings.navSystem, s.manual)
        if (protection != null) protection() else {
            Column(Modifier.fillMaxWidth().glassPanel().padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                    Row(verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        IconTile(if (off) Icons.Outlined.PhoneDisabled else Icons.Outlined.PhoneInTalk)
                        Text(if (setupAvailable) s.testTitle else strings.localized(
                            "Call monitoring", "कॉल की निगरानी", "कॉल निरीक्षण", "Call monitoring"),
                            style = MaterialTheme.typography.titleMedium)
                    }
                    Row(Modifier.background(if (off) CsColors.SurfaceRaised else CsColors.WarnContainer, RoundedCornerShape(20.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        Box(Modifier.size(7.dp).background(if (off) CsColors.TextMuted else CsColors.Warn, RoundedCornerShape(50)))
                        Text(if (off) s.off else s.setup, Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            style = MaterialTheme.typography.labelLarge, color = if (off) CsColors.TextSecondary else CsColors.Warn)
                    }
                }
                if (setupAvailable) {
                    ConsentSteps(status, onConsent, useSettings, requestPhone)
                } else {
                    Text(when (strings) {
                        AppStrings.HI -> "इस संस्करण में कॉल की निगरानी नहीं होती।"
                        AppStrings.MR -> "या आवृत्तीत कॉलचे निरीक्षण केले जात नाही."
                        AppStrings.HINGLISH -> "Is version mein call monitoring band hai."
                        else -> "Standard does not monitor calls or request phone access."
                    }, color = CsColors.TextSecondary, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        testControls()
        AccountSettings()
        AppearancePicker()
        TourEntry()
        Column(Modifier.fillMaxWidth().glassPanel(CsColors.Accent)
            .padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            SectionTitle(strings.languageLabel, Icons.Outlined.Translate, CsColors.Accent)
            LanguageSwitch()
        }
        Text(strings.localized("Offline tools", "ऑफ़लाइन टूल", "ऑफलाइन साधने", "Offline tools"),
            Modifier.padding(start = 4.dp, top = 4.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        com.example.scamcallmonitor.media.PackControls()
        DataControls()
    }
}

@Composable
internal fun ConsentSteps(
    status: TestStatus,
    onConsent: (Boolean) -> Unit,
    useSettings: Boolean,
    requestPhone: () -> Unit
) {
    val s = LocalStrings.current.help
    val off = status == TestStatus.OFF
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
            GlowButton(if (useSettings) s.settings else s.allow, requestPhone)
        }
    }
    OutlinedButton(onClick = { onConsent(off) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        Text(if (off) s.enable else s.stop)
    }
}
