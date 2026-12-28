package com.example.scamcallmonitor.ui.settings

import androidx.compose.runtime.*
import com.example.scamcallmonitor.state.TestMonitor
import com.example.scamcallmonitor.ui.AppStrings
import com.example.scamcallmonitor.gateway.*
import com.example.scamcallmonitor.ui.LocalStrings
import com.example.scamcallmonitor.ui.ProtectionLine
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.*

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

@Composable
internal fun CallProtectionRows() {
    ScreeningLine()
    val s = LocalStrings.current
    val context = LocalContext.current.applicationContext
    var config by remember { mutableStateOf<Connection?>(null) }
    val scope = rememberCoroutineScope()
    LifecycleResumeEffect(context) {
        val job = scope.launch {
            config = withContext(Dispatchers.IO) { runCatching { Connection.load(context) }.getOrNull() }
        }
        onPauseOrDispose { job.cancel() }
    }
    ProtectionLine(s.copyFor("Direct SIM calls", "सीधी सिम कॉल", "थेट सिम कॉल", "Direct SIM calls"),
        s.copyFor("No speech analysis", "बातचीत की जाँच नहीं होती", "संभाषण तपासले जात नाही", "Speech check nahin hota"), false)
    GatewayChecklist(rememberReadiness(config), compact = true)
}
