package com.example.scamcallmonitor.gateway

import android.app.NotificationManager
import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.example.scamcallmonitor.ScamCallApplication
import com.example.scamcallmonitor.media.SpeechModel
import com.example.scamcallmonitor.phone.PhoneService
import com.example.scamcallmonitor.phone.ownsPhone
import com.example.scamcallmonitor.screening.Rule
import com.example.scamcallmonitor.screening.Rules
import com.example.scamcallmonitor.screening.ScreeningStore
import com.example.scamcallmonitor.ui.*
import kotlinx.coroutines.*

/** Local prerequisites only. Neither a network probe nor consent to analyse a call. */
internal data class GatewayReadiness(
    val paired: Boolean, val phone: Boolean, val alerts: Boolean, val model: SpeechModel?,
    val rulesPermit: Boolean, val phonePermissions: Boolean = true
) {
    val controlsReady get() = phone && phonePermissions && alerts
    val ready get() = paired && controlsReady && model == SpeechModel.Tiny && rulesPermit
}

internal fun Rules.permitAnalysis(gateway: String, target: String? = null): Boolean =
    entries[gateway] != Rule.ALLOW && !(automatic && entries[gateway] == Rule.BLOCK) &&
        (target == null || entries[target] != Rule.ALLOW)

internal suspend fun localReadiness(context: Context, config: Connection?, target: String? = null): GatewayReadiness =
    withContext(Dispatchers.IO) {
        val phone = runCatching { context.ownsPhone() }.getOrDefault(false)
        val alerts = runCatching {
            val manager = context.getSystemService(NotificationManager::class.java)
            if (manager.getNotificationChannel(PhoneService.CHANNEL) == null) PhoneService.ensureChannel(manager)
            manager.areNotificationsEnabled() &&
                (manager.getNotificationChannel(PhoneService.CHANNEL)?.importance ?: 0) > NotificationManager.IMPORTANCE_NONE
        }.getOrDefault(false)
        val rulesPermit = config == null || runCatching {
            ScreeningStore(context).update().permitAnalysis(config.number, target)
        }.getOrDefault(false)
        val model = runCatching {
            val speech = ScamCallApplication.instance.speech
            if (speech.included(SpeechModel.Tiny)) SpeechModel.Tiny else speech.current()
        }.getOrNull()
        val grants = listOf(android.Manifest.permission.CALL_PHONE, android.Manifest.permission.READ_PHONE_STATE)
            .all { context.checkSelfPermission(it) == android.content.pm.PackageManager.PERMISSION_GRANTED }
        GatewayReadiness(config != null, phone, alerts, model, rulesPermit, grants)
    }

@Composable
internal fun rememberReadiness(config: Connection?): GatewayReadiness? {
    val app = LocalContext.current.applicationContext
    val pack by ScamCallApplication.instance.speech.revision.collectAsState()
    val rules by ScreeningStore.revision.collectAsState()
    var status by remember(config, pack, rules) { mutableStateOf<GatewayReadiness?>(null) }
    val scope = rememberCoroutineScope()
    LifecycleResumeEffect(config, pack, rules) {
        status = null
        val job = scope.launch { status = localReadiness(app, config) }
        onPauseOrDispose { job.cancel() }
    }
    return status
}

@Composable
internal fun GatewayChecklist(status: GatewayReadiness?, compact: Boolean) {
    val s = LocalStrings.current
    val t = s::localized
    val label = t("Gateway speech", "गेटवे वाणी जाँच", "गेटवे संभाषण", "Gateway speech")
    if (status == null) {
        ProtectionLine(label, "…", false)
        return
    }
    val paired = t("Gateway paired", "गेटवे जुड़ा है", "गेटवे जोडला आहे", "Gateway paired")
    val pair = t("Connect a gateway in System", "सिस्टम में गेटवे जोड़ें", "सिस्टममध्ये गेटवे जोडा", "System mein gateway jodein")
    val choose = t("Choose Guard as default phone", "Guard को डिफ़ॉल्ट फ़ोन चुनें", "Guard डीफॉल्ट फोन निवडा", "Guard ko default phone chunein")
    val grant = t("Allow phone controls", "कॉल नियंत्रण की अनुमति दें", "कॉल नियंत्रणासाठी परवानगी द्या", "Phone controls allow karein")
    val alerts = t("Enable call alerts", "कॉल सूचनाएँ चालू करें", "कॉल सूचना सुरू करा", "Call alerts chalu karein")
    val tiny = if (status.model == SpeechModel.Base)
        t("Replace Base with Tiny for live checks", "लाइव जाँच के लिए Base की जगह Tiny लगाएँ", "थेट तपासणीसाठी Base ऐवजी Tiny बसवा", "Live check ke liye Base ki jagah Tiny lagaayein")
        else t("Install Tiny under Offline speech", "ऑफ़लाइन वाणी में Tiny लगाएँ", "ऑफलाइन वाणीत Tiny बसवा", "Offline speech mein Tiny lagaayein")
    val rules = t("Review gateway number rules", "गेटवे नंबर के नियम जाँचें", "गेटवे क्रमांकाचे नियम तपासा", "Gateway number ke rules check karein")
    if (compact) {
        val detail = when {
            !status.paired -> pair
            !status.alerts -> alerts
            !status.phone -> choose
            !status.phonePermissions -> grant
            status.model != SpeechModel.Tiny -> tiny
            !status.rulesPermit -> rules
            else -> t("Setup complete · Consent needed per call", "सेटअप पूरा · हर कॉल पर सहमति ज़रूरी", "सेटअप पूर्ण · प्रत्येक कॉलवर संमती आवश्यक", "Setup poora · Har call par consent zaroori")
        }
        ProtectionLine(label, detail, status.ready)
        return
    }
    val ready = t("Ready", "तैयार", "तयार", "Taiyaar")
    Column {
        ProtectionLine(label, if (status.paired) paired else pair, status.paired)
        ProtectionLine(t("Phone", "फ़ोन", "फोन", "Phone"), when {
            !status.phone -> choose
            !status.phonePermissions -> grant
            else -> ready
        }, status.phone && status.phonePermissions)
        ProtectionLine(t("Call alerts", "कॉल सूचनाएँ", "कॉल सूचना", "Call alerts"),
            if (status.alerts) ready else alerts, status.alerts)
        ProtectionLine("Tiny", if (status.model == SpeechModel.Tiny) ready else tiny, status.model == SpeechModel.Tiny)
        if (!status.rulesPermit) ProtectionLine(label, rules, false)
        if (!status.ready) Text(t("Speech checks unavailable. You can still use normal calls and manual help.",
            "वाणी जाँच उपलब्ध नहीं। सामान्य कॉल और मैन्युअल मदद उपलब्ध हैं।",
            "संभाषण तपासणी उपलब्ध नाही. सामान्य कॉल आणि मॅन्युअल मदत वापरा.",
            "Speech check uplabdh nahin. Normal call aur manual madad use karein."), color = CsColors.TextSecondary)
    }
}

/** Recheck the exact pairing and capability at confirmation. No retries or automatic calls. */
internal suspend fun verifyCallback(
    active: Connection,
    local: suspend () -> GatewayReadiness,
    probe: suspend () -> Connection = { active.verify() }
) {
    check(active.outbound && local().ready)
    val remote = probe()
    check(remote.outbound && active.samePair(remote) && local().ready)
}
