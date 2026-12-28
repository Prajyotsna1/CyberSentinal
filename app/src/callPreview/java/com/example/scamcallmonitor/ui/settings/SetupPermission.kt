package com.example.scamcallmonitor.ui.settings

import androidx.activity.ComponentActivity
import androidx.compose.runtime.*
import com.example.scamcallmonitor.BuildConfig
import com.example.scamcallmonitor.state.TestMonitor
import com.example.scamcallmonitor.ui.AppStrings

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

@Composable
internal fun CallProtectionRows() {
    if (BuildConfig.FLAVOR == "pilot" && BuildConfig.APPLICATION_ID.endsWith(".device")) {
        DeviceTools()
    } else com.example.scamcallmonitor.ui.ManualCallLine()
}

// Manual checks have no runtime permissions. Call exercises manage access only when used.
@Composable
internal fun TourAccess(@Suppress("UNUSED_PARAMETER") monitor: TestMonitor) = Unit
