package com.example.scamcallmonitor.ui.settings

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.example.scamcallmonitor.gateway.GatewaySettings
import com.example.scamcallmonitor.gateway.rememberReadiness
import com.example.scamcallmonitor.state.TestMonitor
import com.example.scamcallmonitor.ui.LocalStrings
import com.example.scamcallmonitor.ui.ProtectionLine

@Composable
internal fun SettingsScreen(monitor: TestMonitor, testControls: @Composable () -> Unit = {}) {
    MonitoringSettings(monitor.status.collectAsState().value, monitor::setConsent, false,
        setupAvailable = monitor.setupAvailable, testControls = testControls,
        protection = {
            DeviceTools(guard = true)
            SimWarningSettings(rememberReadiness(null)?.controlsReady == true)
            ScreeningSettings(screeningOnly = false)
            GatewaySettings()
        }) {}
}

// The companion owns its microphone and invitations. Send only a launcher intent.
private fun Context.pilotLauncher(): Intent? {
    val pilot = "com.example.scamcallmonitor.pilot.device"
    if (packageManager.checkSignatures(packageName, pilot) != PackageManager.SIGNATURE_MATCH) return null
    return packageManager.getLaunchIntentForPackage(pilot)
}

@Composable
internal fun SimSpeechEntry() {
    val s = LocalStrings.current
    ProtectionLine(s.copyFor("Direct SIM calls", "सीधी सिम कॉल", "थेट सिम कॉल", "Direct SIM calls"),
        s.copyFor("Check caller’s words manually · No speech analysis",
            "कॉलर के शब्द खुद जाँचें · बातचीत नहीं सुनी जाती",
            "कॉलरचे शब्द स्वतः तपासा · संभाषण ऐकले जात नाही",
            "Caller ke words manually check karein · Speech check nahin hota"), false)
}

@Composable
internal fun PilotCallEntry() {
    val s = LocalStrings.current
    val context = LocalContext.current
    var pilot by remember(context) { mutableStateOf(false) }
    LifecycleResumeEffect(context) {
        pilot = context.pilotLauncher() != null
        onPauseOrDispose {}
    }
    if (pilot) {
        OutlinedButton(onClick = {
            pilot = runCatching {
                context.startActivity(requireNotNull(context.pilotLauncher()))
            }.isSuccess
        }, modifier = Modifier.fillMaxWidth()) {
            Text(s.copyFor("Wi-Fi call or speakerphone check in Pilot",
                "Pilot में वाई-फ़ाई कॉल या स्पीकरफ़ोन जाँच", "Pilot मध्ये वाय-फाय कॉल किंवा स्पीकरफोन तपासणी",
                "Pilot mein Wi-Fi call ya speakerphone check"))
        }
    }
}
