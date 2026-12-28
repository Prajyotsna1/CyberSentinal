package com.example.scamcallmonitor.ui.settings

import android.content.Intent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Call
import androidx.compose.runtime.*
import com.example.scamcallmonitor.phone.DialActivity
import com.example.scamcallmonitor.phone.PhoneService
import com.example.scamcallmonitor.phone.PhoneStrings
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
internal fun CallProtectionRows() {
    val s = LocalStrings.current
    val context = LocalContext.current
    var config by remember { mutableStateOf<Connection?>(null) }
    val scope = rememberCoroutineScope()
    LifecycleResumeEffect(context) {
        val job = scope.launch {
            config = withContext(Dispatchers.IO) { runCatching { Connection.load(context) }.getOrNull() }
        }
        onPauseOrDispose { job.cancel() }
    }
    val status = rememberReadiness(config)
    SimSpeechEntry()
    ProtectionLine(s.copyFor("SIM controls", "सिम नियंत्रण", "सिम नियंत्रण", "SIM controls"),
        when {
            status == null -> "…"
            !status.alerts -> s.copyFor("Allow call alerts", "कॉल अलर्ट की अनुमति दें", "कॉल सूचना चालू करा", "Call alerts allow karein")
            !status.phone -> s.copyFor("Choose default phone", "डिफ़ॉल्ट फ़ोन चुनें", "डीफॉल्ट फोन निवडा", "Default phone chunein")
            !status.phonePermissions -> s.copyFor("Allow phone controls", "कॉल नियंत्रण की अनुमति दें", "कॉल नियंत्रणासाठी परवानगी द्या", "Phone controls allow karein")
            else -> s.copyFor("Ready", "तैयार", "तयार", "Taiyaar")
        }, status?.controlsReady == true)
    SimWarningSettings(status?.controlsReady == true, compact = true)
    ScreeningLine()
    if (config != null) GatewayChecklist(status, compact = true)
    val service by PhoneService.bound.collectAsState()
    val current = service?.takeIf { it.book.calls.collectAsState().value.isNotEmpty() }
    val phone = PhoneStrings(s)
    GlowButton(if (current == null) phone.dialPad else phone.backToCall, onClick = {
        if (current != null) current.onBringToForeground(false)
        else context.startActivity(Intent(context, DialActivity::class.java).setAction(Intent.ACTION_DIAL))
    }, icon = Icons.Outlined.Call)
    if (current == null) PilotCallEntry()
}
