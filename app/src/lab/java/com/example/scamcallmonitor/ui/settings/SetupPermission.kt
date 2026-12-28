package com.example.scamcallmonitor.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.scamcallmonitor.state.TestMonitor
import com.example.scamcallmonitor.ui.LocalStrings
import com.example.scamcallmonitor.ui.OptionalAccess
import com.example.scamcallmonitor.ui.glassPanel
import com.example.scamcallmonitor.ui.help.help

// This build owns no screening role.
internal fun androidx.activity.ComponentActivity.refreshCallAccess() = Unit

@Composable
internal fun SettingsScreen(monitor: TestMonitor, testControls: @Composable () -> Unit = {}) {
    PhoneAccess(monitor) { status, settings, request ->
        MonitoringSettings(status, monitor::setConsent, settings, testControls = testControls, requestPhone = request)
    }
}

@Composable
internal fun TourAccess(monitor: TestMonitor) {
    OptionalAccess(LocalStrings.current.help.testTitle) {
        PhoneAccess(monitor) { status, settings, request ->
            Column(Modifier.fillMaxWidth().glassPanel().padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ConsentSteps(status, monitor::setConsent, settings, request)
            }
        }
    }
}

@Composable
internal fun CallProtectionRows() = com.example.scamcallmonitor.ui.ManualCallLine()
