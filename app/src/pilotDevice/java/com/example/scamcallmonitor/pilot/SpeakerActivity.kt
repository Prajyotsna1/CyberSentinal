package com.example.scamcallmonitor.pilot

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.scamcallmonitor.detection.check.*
import com.example.scamcallmonitor.protectPrivateWindow
import com.example.scamcallmonitor.ui.*
import com.example.scamcallmonitor.ui.settings.copyFor
import kotlinx.coroutines.*

class SpeakerActivity : ComponentActivity() {
    private var session by mutableStateOf<SpeakerSession?>(null)
    private var agreed by mutableStateOf(false)
    private var stage by mutableStateOf(Listening.READY)
    private var warning by mutableStateOf<Warning?>(null)

    private fun stop(result: Listening = Listening.STOPPED) {
        session?.stop()
        session = null
        agreed = false
        stage = result
        warning = null
    }

    override fun onPause() {
        if (session != null) stop()
        agreed = false
        super.onPause()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        protectPrivateWindow()
        AppLanguageState.init(this)
        setContent {
            SaffronTheme {
                Box(Modifier.fillMaxSize().sentinelBackdrop()) {
                    Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)) { Panel() }
                }
            }
        }
    }

    @Composable private fun Panel() {
        val s = LocalStrings.current
        val t = s::copyFor
        val active = session
        var sound by remember(active) { mutableStateOf(false) }
        var phrases by remember(active) { mutableIntStateOf(0) }
        fun permitted() = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        var granted by remember { mutableStateOf(permitted()) }
        var denied by remember { mutableStateOf(false) }
        LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { granted = permitted() }
        val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            granted = it
            denied = !it
        }
        ScreenTitle(t("Speakerphone check", "स्पीकरफ़ोन जाँच", "स्पीकरफोन तपासणी", "Speakerphone check"))
        if (active != null) {
            KeepCheckVisible()
            LaunchedEffect(active) {
                val result = try {
                    check(checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
                    active.listen { heard, count, alert ->
                        stage = Listening.ACTIVE
                        sound = heard
                        phrases = count
                        if (alert != null && warning != alert) {
                            warning = alert
                            window.decorView.performHapticFeedback(HapticFeedbackConstants.REJECT)
                        }
                    }
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { Listening.FAILED }
                if (session === active) stop(result)
            }
            Text(if (stage == Listening.LOADING) "Tiny…" else
                t("Microphone on · English", "माइक चालू · अंग्रेज़ी", "माइक सुरू · इंग्रजी", "Mic on · English"),
                Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = CsColors.Warn)
            Button(onClick = { stop() }, modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(CsColors.DangerStrong, CsColors.OnDanger)) {
                Text(t("Stop check", "जाँच रोकें", "तपासणी थांबवा", "Check rokein"))
            }
            warning?.let { alert ->
                Column(Modifier.fillMaxWidth().glassPanel().padding(14.dp).semantics(mergeDescendants = true) {
                    liveRegion = LiveRegionMode.Assertive
                }) {
                    Text(if (alert.level == Level.DANGER) s.check.danger else s.check.caution,
                        style = MaterialTheme.typography.titleLarge, color = CsColors.Warn)
                    s.reasonText(alert.reason, Kind.GIVE_CODE in alert.demands)?.let { Text(it) }
                }
            }
            if (stage == Listening.ACTIVE) {
                Text(if (sound) t("Sound detected", "आवाज़ मिली", "आवाज ऐकू आला", "Awaaz mili")
                    else t("Quiet · place near the other speaker", "शांत · दूसरे स्पीकर के पास रखें",
                        "शांत · दुसऱ्या स्पीकरजवळ ठेवा", "Quiet · doosre speaker ke paas rakhein"))
                Text(t("Phrases checked", "जाँचे गए वाक्य", "तपासलेली वाक्ये", "Checked phrases") + " · " + phrases)
            }
        } else {
            val status = when (stage) {
                Listening.FAILED -> t("Check interrupted. Use a separate idle phone and check microphone access.",
                    "जाँच रुकी। अलग खाली फ़ोन और माइक की अनुमति जाँचें।", "तपासणी थांबली. दुसरा मोकळा फोन व माइकची परवानगी तपासा.",
                    "Check ruka. Alag idle phone aur mic permission check karein.")
                Listening.PACK -> t("Install Tiny in System → Offline speech.", "सिस्टम → ऑफ़लाइन स्पीच में Tiny इंस्टॉल करें।",
                    "सिस्टम → ऑफलाइन स्पीचमध्ये Tiny बसवा.", "System → Offline speech mein Tiny lagayein.")
                Listening.STOPPED -> t("Check stopped", "जाँच रुकी", "तपासणी थांबली", "Check ruk gaya")
                else -> null
            }
            status?.let { Text(it, color = CsColors.Warn) }
            Text(t("Put a SIM call on speaker on a different phone. Place this phone nearby. With everyone’s permission, Tiny checks English speech here. No recording or transcript is saved.",
                "दूसरे फ़ोन पर सिम कॉल स्पीकर पर रखें। यह फ़ोन पास रखें। सबकी अनुमति से Tiny यहाँ अंग्रेज़ी जाँचता है। आवाज़ या टेक्स्ट सेव नहीं होगा।",
                "दुसऱ्या फोनवर सिम कॉल स्पीकरवर ठेवा. हा फोन जवळ ठेवा. सर्वांच्या संमतीने Tiny इथे इंग्रजी तपासतो. आवाज किंवा मजकूर जतन होत नाही.",
                "Doosre phone par SIM call speaker par rakhein. Yeh phone paas rakhein. Sabki permission se Tiny yahin English check karega. Audio ya transcript save nahin hoga."))
            if (!granted) {
                Button(onClick = {
                    if (!denied) permission.launch(Manifest.permission.RECORD_AUDIO)
                    else startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
                }) { Text(t("Allow microphone", "माइक की अनुमति दें", "माइकची परवानगी द्या", "Mic allow karein")) }
            } else {
                Row(Modifier.toggleable(agreed, role = Role.Checkbox) { agreed = it }.heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(agreed, null)
                    Text(t("Everyone present and on the call agrees", "यहाँ और कॉल पर सभी सहमत हैं",
                        "येथे व कॉलवरील सर्वांची संमती आहे", "Yahaan aur call par sab raazi hain"))
                }
                Button(enabled = agreed, onClick = {
                    if (agreed && permitted() && hasWindowFocus() && session == null) {
                        stage = Listening.LOADING
                        session = SpeakerSession(this)
                    }
                }, modifier = Modifier.fillMaxWidth()) {
                    Text(t("Start check", "जाँच शुरू करें", "तपासणी सुरू करा", "Check shuru karein"))
                }
            }
            TextButton(onClick = { finish() }) { Text(s.close) }
        }
        Text(t("Any nearby voice can trigger warnings. Checks can miss scams. Stop when anyone withdraws or the call ends. Leaving this screen or reaching 15 minutes stops the check.",
            "आसपास की कोई भी आवाज़ चेतावनी दे सकती है। धोखा छूट सकता है। सहमति हटने या कॉल खत्म होने पर रोकें। स्क्रीन छोड़ने या 15 मिनट में जाँच रुकती है।",
            "जवळच्या कुठल्याही आवाजाने इशारा येऊ शकतो. फसवणूक सुटू शकते. संमती मागे घेतल्यावर किंवा कॉल संपल्यावर थांबवा. स्क्रीन सोडल्यास किंवा 15 मिनिटांनी तपासणी थांबते.",
            "Kisi bhi awaaz par warning aa sakti hai. Scam miss ho sakta hai. Consent hate ya call khatam ho toh rokein. Screen chhodne ya 15 min par check rukta hai."))
    }
}
