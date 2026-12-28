package com.example.scamcallmonitor.ui.settings

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import com.example.scamcallmonitor.phone.DialActivity
import com.example.scamcallmonitor.phone.PhoneService
import com.example.scamcallmonitor.phone.PhoneStrings
import com.example.scamcallmonitor.state.TestMonitor
import com.example.scamcallmonitor.ui.AppStrings
import com.example.scamcallmonitor.ui.GlowButton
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
internal fun CallProtectionRows() {
    val s = LocalStrings.current
    val context = LocalContext.current
    var pilot by remember { mutableStateOf(false) }
    var config by remember { mutableStateOf<Connection?>(null) }
    val scope = rememberCoroutineScope()
    LifecycleResumeEffect(context) {
        pilot = context.pilotLauncher() != null
        val job = scope.launch {
            config = withContext(Dispatchers.IO) { runCatching { Connection.load(context) }.getOrNull() }
        }
        onPauseOrDispose { job.cancel() }
    }
    val status = rememberReadiness(config)
    ProtectionLine(s.copyFor("SIM controls", "सिम नियंत्रण", "सिम नियंत्रण", "SIM controls"),
        when {
            status == null -> "…"
            !status.alerts -> s.copyFor("Allow call alerts", "कॉल अलर्ट की अनुमति दें", "कॉल सूचना चालू करा", "Call alerts allow karein")
            !status.phone -> s.copyFor("Choose Guard as default phone", "Guard को डिफ़ॉल्ट फ़ोन चुनें", "Guard डीफॉल्ट फोन निवडा", "Guard ko default phone chunein")
            !status.phonePermissions -> s.copyFor("Allow phone controls", "कॉल नियंत्रण की अनुमति दें", "कॉल नियंत्रणासाठी परवानगी द्या", "Phone controls allow karein")
            else -> s.copyFor("Ready", "तैयार", "तयार", "Taiyaar")
        }, status?.controlsReady == true)
    SimWarningSettings(status?.controlsReady == true, compact = true)
    ScreeningLine()
    ProtectionLine(s.copyFor("Direct SIM calls", "सीधी सिम कॉल", "थेट सिम कॉल", "Direct SIM calls"),
        s.copyFor("Check caller’s words manually · No speech analysis",
            "कॉलर के शब्द खुद जाँचें · बातचीत नहीं सुनी जाती",
            "कॉलरचे शब्द स्वतः तपासा · संभाषण ऐकले जात नाही",
            "Caller ke words manually check karein · Speech check nahin hota"), false)
    if (config != null) GatewayChecklist(status, compact = true)
    val service by PhoneService.bound.collectAsState()
    val current = service?.takeIf { it.book.calls.collectAsState().value.isNotEmpty() }
    val phone = PhoneStrings(s)
    GlowButton(if (current == null) phone.dialPad else phone.backToCall, onClick = {
        if (current != null) current.onBringToForeground(false)
        else context.startActivity(Intent(context, DialActivity::class.java).setAction(Intent.ACTION_DIAL))
    }, icon = Icons.Outlined.Call)
    if (pilot && current == null) {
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
