package com.example.scamcallmonitor.ui.settings

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.scamcallmonitor.BuildConfig
import com.example.scamcallmonitor.state.TestMonitor
import com.example.scamcallmonitor.ui.AppStrings
import com.example.scamcallmonitor.ui.glassPanel
import com.example.scamcallmonitor.ui.sentinelBackdrop
import com.example.scamcallmonitor.ui.GlowButton
import com.example.scamcallmonitor.ui.CsColors
import com.example.scamcallmonitor.ui.LocalStrings

internal fun ComponentActivity.refreshCallAccess() = Unit

@Composable
internal fun SettingsScreen(monitor: TestMonitor, testControls: @Composable () -> Unit = {}) {
    MonitoringSettings(monitor.status.collectAsState().value, monitor::setConsent, false,
        setupAvailable = monitor.setupAvailable, testControls = testControls,
        protection = if (monitor.setupAvailable) null else ({ DeviceTools(); CallTools() })) {}
}

internal fun AppStrings.copyFor(en: String, hi: String, mr: String, roman: String) = when (this) {
    AppStrings.HI -> hi
    AppStrings.MR -> mr
    AppStrings.HINGLISH -> roman
    else -> en
}

/** The dialog owns the session. No call state survives pause, navigation or recreation. */
@Composable
internal fun PreviewPanel(title: String, note: String, content: @Composable ColumnScope.() -> Unit) {
    val strings = LocalStrings.current
    var open by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { open = false }
    Column(Modifier.fillMaxWidth().glassPanel().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(note, color = CsColors.TextSecondary)
        GlowButton(title, { open = true })
    }
    if (open) Dialog(onDismissRequest = { open = false },
        properties = DialogProperties(usePlatformDefaultWidth = false, securePolicy = SecureFlagPolicy.SecureOn)) {
        Box(Modifier.fillMaxSize().sentinelBackdrop()) {
            Column(Modifier.safeDrawingPadding()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = { open = false }) { Text(strings.close) }
                }
                HorizontalDivider()
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    content()
                }
            }
        }
    }
}

@Composable
internal fun CallProtectionRows() {
    if (BuildConfig.FLAVOR == "pilot" && BuildConfig.APPLICATION_ID.endsWith(".device")) {
        DeviceTools()
    } else com.example.scamcallmonitor.ui.ManualCallLine()
}

// Manual checks have no runtime permissions. Call exercises manage access only when used.
@Composable
internal fun TourAccess(@Suppress("UNUSED_PARAMETER") monitor: TestMonitor) = Unit
