package com.example.scamcallmonitor.ui.settings

import androidx.compose.runtime.*
import com.example.scamcallmonitor.state.TestMonitor
import com.example.scamcallmonitor.ui.AppStrings
import com.example.scamcallmonitor.gateway.GatewaySettings

internal fun AppStrings.copyFor(en: String, hi: String, mr: String, roman: String) = when (this) {
    AppStrings.HI -> hi
    AppStrings.MR -> mr
    AppStrings.HINGLISH -> roman
    else -> en
}

@Composable
internal fun SettingsScreen(monitor: TestMonitor, testControls: @Composable () -> Unit = {}) {
    MonitoringSettings(monitor.status.collectAsState().value, monitor::setConsent, false,
        setupAvailable = monitor.setupAvailable, testControls = testControls,
        protection = {
            DeviceTools(guard = true)
            ScreeningSettings(screeningOnly = false)
            GatewaySettings()
        }) {}
}
