package com.example.scamcallmonitor.ui.settings

import android.Manifest
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.core.net.toUri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import com.example.scamcallmonitor.state.TestMonitor
import com.example.scamcallmonitor.state.TestStatus

// This build owns no screening role.
internal fun androidx.activity.ComponentActivity.refreshCallAccess() = Unit

@Composable
internal fun SettingsScreen(monitor: TestMonitor, testControls: @Composable () -> Unit = {}) {
    val status by monitor.status.collectAsState()
    val activity = LocalActivity.current
    val phone = Manifest.permission.READ_PHONE_STATE
    var useSettings by rememberSaveable { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        useSettings = !granted && activity?.shouldShowRequestPermissionRationale(phone) == false
        monitor.refresh()
    }
    MonitoringSettings(status, monitor::setConsent, useSettings, testControls = testControls) {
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

