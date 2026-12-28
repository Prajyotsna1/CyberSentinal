package com.example.scamcallmonitor.ui.settings

import androidx.compose.runtime.*
import com.example.scamcallmonitor.state.TestMonitor

@Composable
internal fun SettingsScreen(monitor: TestMonitor, testControls: @Composable () -> Unit = {}) {
    val protection: (@Composable () -> Unit)? = if (monitor.setupAvailable) null else ({ ScreeningSettings() })
    MonitoringSettings(monitor.status.collectAsState().value, monitor::setConsent, false,
        setupAvailable = monitor.setupAvailable, testControls = testControls, protection = protection) {}
}

@Composable
internal fun CallProtectionRows() {
    ScreeningLine()
    com.example.scamcallmonitor.ui.ManualCallLine()
}
