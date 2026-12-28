package com.example.scamcallmonitor.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import com.example.scamcallmonitor.state.TestMonitor

// This build owns no screening role.
internal fun androidx.activity.ComponentActivity.refreshCallAccess() = Unit

@Composable
internal fun SettingsScreen(monitor: TestMonitor, testControls: @Composable () -> Unit = {}) {
    MonitoringSettings(monitor.status.collectAsState().value, monitor::setConsent, false,
        setupAvailable = monitor.setupAvailable, testControls = testControls) {}
}

@Composable
internal fun CallProtectionRows() {
    if (com.example.scamcallmonitor.BuildConfig.APPLICATION_ID == "dev.cybersentinel.transcript") {
        val context = androidx.compose.ui.platform.LocalContext.current
        androidx.compose.material3.OutlinedButton(onClick = {
            context.startActivity(android.content.Intent().setClassName(context, "dev.cybersentinel.transcript.PairActivity"))
        }) { androidx.compose.material3.Text("Live SIM scam detection") }
    } else com.example.scamcallmonitor.ui.ManualCallLine()
}

// Manual checks have no runtime permissions. Call exercises manage access only when used.
@Composable
internal fun TourAccess(@Suppress("UNUSED_PARAMETER") monitor: TestMonitor) = Unit
