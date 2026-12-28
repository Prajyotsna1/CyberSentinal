package com.example.scamcallmonitor.ui.settings

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.scamcallmonitor.phone.WARNING_CHANNEL
import com.example.scamcallmonitor.phone.canWarn
import com.example.scamcallmonitor.phone.hasUsageAccess
import com.example.scamcallmonitor.ui.*

@Composable
internal fun SimWarningSettings(controlsReady: Boolean, compact: Boolean = false) {
    val context = LocalContext.current
    val t = LocalStrings.current::copyFor
    var usage by remember { mutableStateOf(false) }
    var notices by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        usage = context.hasUsageAccess()
        notices = runCatching { context.canWarn() }.getOrDefault(false)
    }
    val supported = Build.VERSION.SDK_INT >= 35
    val title = t("Automatic app warnings", "अपने आप ऐप चेतावनी", "स्वयंचलित ॲप सूचना", "Automatic app alerts")
    val status = when {
        !supported -> t("Requires Android 15 or later", "Android 15 या नया चाहिए",
            "Android 15 किंवा नंतरची आवृत्ती हवी", "Android 15 ya naya chahiye")
        !controlsReady -> t("Set up SIM call controls first", "पहले सिम कॉल नियंत्रण सेट करें",
            "आधी सिम कॉल नियंत्रण सेट करा", "Pehle SIM call controls set karein")
        !notices -> t("Enable high-priority warnings", "उच्च प्राथमिकता वाली चेतावनी चालू करें",
            "उच्च प्राधान्याच्या सूचना चालू करा", "High priority alerts chalu karein")
        !usage -> t("Off · Allow Usage access", "बंद · उपयोग का ऐक्सेस दें",
            "बंद · वापराचा ॲक्सेस द्या", "Off · Usage access dein")
        else -> t("On for supported apps during SIM calls", "सिम कॉल में चुने हुए ऐप के लिए चालू",
            "सिम कॉलमध्ये निवडक ॲपसाठी सुरू", "SIM calls par supported apps ke liye on")
    }
    val ready = usage && notices && controlsReady
    if (compact) {
        ProtectionLine(title, status, ready)
        return
    }
    Column(Modifier.fillMaxWidth().glassPanel().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        Text(status, style = MaterialTheme.typography.titleSmall, color = if (ready) CsColors.Safe else CsColors.TextSecondary)
        if (!supported) return@Column
        Text(t("Guard warns you if a payment, authenticator or remote support app opens during a SIM call. No need to open Guard. An alert alone doesn’t prove fraud.",
            "सिम कॉल में भुगतान, ऑथेंटिकेटर या रिमोट सपोर्ट ऐप खुले तो चेतावनी मिलती है। Guard खोलना नहीं पड़ता। चेतावनी धोखे का सबूत नहीं है।",
            "सिम कॉलवर पेमेंट, ऑथेंटिकेटर किंवा रिमोट सपोर्ट ॲप उघडल्यास सूचना मिळते. Guard उघडण्याची गरज नाही. सूचना म्हणजे फसवणुकीचा पुरावा नाही.",
            "SIM call par payment, authenticator ya remote support app khulne par alert milega. Guard kholna nahin padta. Alert se fraud prove nahin hota."))
        Text(t("Usage access can reveal your app history. Guard asks only about the apps below during a single connected call. It can’t hear the call or read screens or codes. It saves and sends none of these events.",
            "उपयोग का ऐक्सेस ऐप का इतिहास दिखा सकता है। Guard सिर्फ़ एक जुड़ी कॉल के दौरान नीचे के ऐप खुलने की जानकारी माँगता है। यह कॉल, स्क्रीन या कोड नहीं पढ़ता। यह जानकारी न सहेजी जाती है, न भेजी जाती है।",
            "वापराच्या ॲक्सेसमुळे ॲपचा इतिहास दिसू शकतो. Guard एकच कॉल जोडलेला असताना खालील ॲप उघडल्याची माहिती मागते. कॉल ऐकत नाही, स्क्रीन किंवा कोड वाचत नाही. माहिती साठवत किंवा पाठवत नाही.",
            "Usage access se app history dikh sakti hai. Guard ek connected call par sirf neeche ke apps khulne ki jaankari maangta hai. Call nahin sunta, screen ya code nahin padhta. Ye jaankari save ya send nahin hoti."),
            style = MaterialTheme.typography.bodyMedium, color = CsColors.TextSecondary)
        Text("Google Pay · PhonePe · Paytm · BHIM · YONO SBI · iMobile · Axis Mobile · AnyDesk · TeamViewer QuickSupport / Host · Google / Microsoft Authenticator",
            style = MaterialTheme.typography.bodySmall, color = CsColors.TextSecondary)
        if (controlsReady && !notices) {
            Button(onClick = {
                failed = runCatching {
                    context.startActivity(Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        .putExtra(Settings.EXTRA_CHANNEL_ID, WARNING_CHANNEL))
                }.isFailure
            }) { Text(t("Warning settings", "चेतावनी सेटिंग", "सूचना सेटिंग्ज", "Alert settings")) }
        }
        if (usage || (controlsReady && notices)) {
            OutlinedButton(onClick = {
                val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
                failed = runCatching {
                    context.startActivity(Intent(intent).setData(Uri.fromParts("package", context.packageName, null)))
                }.recoverCatching { context.startActivity(intent) }.isFailure
            }) {
                Text(if (usage) t("Manage Usage access", "उपयोग का ऐक्सेस बदलें",
                    "वापराचा ॲक्सेस बदला", "Usage access badlein")
                else t("Open Usage access", "उपयोग का ऐक्सेस खोलें", "वापराचा ॲक्सेस उघडा", "Usage access kholein"))
            }
        }
        if (failed) Text(t("Open Android Settings and search for CyberSentinel Guard.",
            "Android सेटिंग में CyberSentinel Guard खोजें।", "Android सेटिंग्जमध्ये CyberSentinel Guard शोधा.",
            "Android settings mein CyberSentinel Guard dhoondhein."), color = CsColors.Warn)
    }
}
