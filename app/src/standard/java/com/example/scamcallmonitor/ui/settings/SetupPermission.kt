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
