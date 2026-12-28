package com.example.scamcallmonitor.ui.settings

import android.content.Intent
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.example.scamcallmonitor.gateway.GatewaySettings
import com.example.scamcallmonitor.gateway.rememberReadiness
import com.example.scamcallmonitor.state.TestMonitor
import com.example.scamcallmonitor.ui.LocalStrings
import dev.cybersentinel.transcript.PairActivity

@Composable
internal fun SettingsScreen(monitor: TestMonitor, testControls: @Composable () -> Unit = {}) {
    PhoneAccess(monitor) { status, useSettings, requestPhone ->
        MonitoringSettings(status, monitor::setConsent, useSettings, testControls = {
            testControls()
            PreviewPanel("Exercise call permissions", "Optional call-state access pauses exercises during a real call.") {
                ConsentSteps(status, monitor::setConsent, useSettings, requestPhone)
            }
        }, protection = {
            SimSpeechEntry()
            DeviceTools(guard = true)
            SimWarningSettings(rememberReadiness(null)?.controlsReady == true)
            ScreeningSettings(screeningOnly = false)
            GatewaySettings()
            PilotCallEntry()
            PhonePracticeTools()
            PilotPracticeTools()
        }, requestPhone = requestPhone)
    }
}

@Composable
internal fun SimSpeechEntry() {
    val context = LocalContext.current
    OutlinedButton(
        onClick = { context.startActivity(Intent(context, PairActivity::class.java)) },
        modifier = Modifier.fillMaxWidth()
    ) { Text("Live SIM scam detection") }
}

@Composable
internal fun PilotCallEntry() {
    val s = LocalStrings.current
    PreviewPanel(s.copyFor("Wi-Fi and speakerphone checks", "वाई-फ़ाई और स्पीकरफ़ोन जाँच",
        "वाय-फाय आणि स्पीकरफोन तपासणी", "Wi-Fi aur speakerphone check"),
        s.copyFor("Start a private Wi-Fi call or check a nearby speakerphone call.",
            "निजी वाई-फ़ाई कॉल शुरू करें या पास की स्पीकरफ़ोन कॉल जाँचें।",
            "खासगी वाय-फाय कॉल सुरू करा किंवा जवळचा स्पीकरफोन कॉल तपासा.",
            "Private Wi-Fi call shuru karein ya paas ki speakerphone call check karein.")) {
        PilotDeviceTools()
    }
}
