package com.example.scamcallmonitor.ui.settings

import android.Manifest
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.example.scamcallmonitor.state.TestMonitor
import com.example.scamcallmonitor.state.TestStatus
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
private fun PhoneAccess(monitor: TestMonitor, content: @Composable (TestStatus, Boolean, () -> Unit) -> Unit) {
    val status by monitor.status.collectAsState()
    val activity = LocalActivity.current
    val phone = Manifest.permission.READ_PHONE_STATE
    var useSettings by rememberSaveable { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        useSettings = !granted && activity?.shouldShowRequestPermissionRationale(phone) == false
        monitor.refresh()
    }
    content(status, useSettings) {
        if (monitor.status.value == TestStatus.NEEDS_PERMISSION) {
            if (useSettings && activity != null) {
                val uri = ("package:" + activity.packageName).toUri()
                activity.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri))
            } else {
                permission.launch(phone)
            }
        }
    }
}


@Composable
internal fun CallProtectionRows() = com.example.scamcallmonitor.ui.ManualCallLine()
