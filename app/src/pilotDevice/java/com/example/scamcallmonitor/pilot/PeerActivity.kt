package com.example.scamcallmonitor.pilot

import com.example.scamcallmonitor.PrivateEditor
import com.example.scamcallmonitor.protectPrivateWindow
import com.example.scamcallmonitor.BuildConfig
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.scamcallmonitor.detection.check.*
import com.example.scamcallmonitor.ui.*
import com.example.scamcallmonitor.ui.help.help
import com.example.scamcallmonitor.ui.settings.copyFor

class PeerActivity : ComponentActivity() {
    internal companion object {
        private var foreground: PeerActivity? = null
        val visible get() = foreground != null
        val focused get() = foreground?.hasWindowFocus() == true
    }

    override fun onResume() { super.onResume(); foreground = this }
    override fun onPause() {
        if (foreground === this) {
            foreground = null
            PeerService.current?.let { if (PeerService.view.value.link == Link.TALKING) it.stopAnalysis(Loss.ALERTS) }
        }
        super.onPause()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus && foreground === this) PeerService.current?.disarm()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        protectPrivateWindow()
        AppLanguageState.init(this)
        setContent {
            SaffronTheme {
                Box(Modifier.fillMaxSize().sentinelBackdrop()) {
                    val scroll = rememberScrollState()
                    val view by PeerService.view.collectAsState()
                    LaunchedEffect(view.link, view.stopped, view.warnings, view.localConsent) {
                        scroll.scrollTo(0)
                        if (view.warning != null && view.vibrate && visible) {
                            window.decorView.performHapticFeedback(HapticFeedbackConstants.REJECT)
                        }
                    }
                    Column(Modifier.safeDrawingPadding().imePadding().verticalScroll(scroll).padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Screen(view)
                    }
                }
            }
        }
    }

    @Composable private fun Screen(state: PeerView) {
        val strings = LocalStrings.current
        val t = strings::copyFor
        val s = remember(strings) { PilotStrings(strings) }
        val call = PeerService.current
        if (state.localConsent && state.stopped == null) KeepCheckVisible()
        ScreenTitle(if (BuildConfig.DESKTOP_PAIRING) t("Private test call", "निजी परीक्षण कॉल", "खास चाचणी कॉल", "Private test call")
            else t("Wi-Fi call", "वाई-फ़ाई कॉल", "वाय-फाय कॉल", "Wi-Fi call"))
        if (state.link in listOf(Link.IDLE, Link.ENDED, Link.FAILED)) {
            if (state.link == Link.FAILED) Text(t("Call unavailable or interrupted. Check both devices and use new invitations.",
                "कॉल उपलब्ध नहीं या कट गई। दोनों फ़ोन जाँचें और नए आमंत्रण लें।",
                "कॉल उपलब्ध नाही किंवा तुटला. दोन्ही फोन तपासा व नवीन आमंत्रणे वापरा.",
                "Call nahin lagi ya kat gayi. Dono phone check karein aur naye invites lein."), color = CsColors.Warn)
            if (state.link == Link.ENDED) Text(s.ended)
            AutoControls(state, call)
            Column(Modifier.fillMaxWidth().glassPanel().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)) { Join() }
            TextButton(onClick = { finish() }) { Text(strings.close) }
            return
        }
        if (state.link == Link.CONNECTING || state.link == Link.ENDING) {
            val code by PeerService.invitationCode.collectAsState()
            code?.let { ShowInvite(it) }
            LinearProgressIndicator(Modifier.fillMaxWidth())
            Text(if (state.link == Link.ENDING) s.end else t("Connecting…", "जोड़ रहे हैं…", "जोडत आहोत…", "Connect ho raha hai…"))
        } else {
            if (state.auto.stage == EndStage.SUBMITTED) {
                AutoControls(state, call)
                OutlinedButton(onClick = { call?.stopAnalysis(Loss.WITHDRAWN) }) { Text(s.stop) }
                return
            }
            if (state.warning != null) CallWarning(state, call)
            if (state.trial != null && (state.localConsent || state.auto.stage == EndStage.UNCONFIRMED))
                AutoControls(state, call)
            Text(if (state.link == Link.HELD) t("On hold", "होल्ड पर", "होल्डवर", "Hold par") else strings.statusOnCall)
            if (state.stopped != null) {
                Text(s.stopped + " " + s.loss(state.stopped), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            } else if (state.link == Link.TALKING && state.warning == null) {
                if (!state.localConsent) {
                    state.trial?.let { TrialDisclosure(it) }
                    var language by remember(call) { mutableStateOf(Spoken.EN) }
                    Text(t("Optional scam check. Each phone processes the other voice locally after both people agree. No audio or transcript is saved. Either person can stop. Use a headset. Both phones need Tiny for the English voice check.",
                        "धोखाधड़ी की जाँच वैकल्पिक है। सहमति के बाद हर फ़ोन दूसरे की आवाज़ यहीं जाँचता है। आवाज़ या टेक्स्ट सेव नहीं होगा। कोई भी रोक सकता है। हेडसेट इस्तेमाल करें। अंग्रेज़ी जाँच के लिए दोनों फ़ोन में Tiny चाहिए।",
                        "फसवणूक तपासणी ऐच्छिक आहे. दोघांच्या संमतीनंतर प्रत्येक फोन दुसऱ्याचा आवाज स्वतः तपासतो. आवाज वा मजकूर जतन होत नाही. कोणीही थांबवू शकते. हेडसेट वापरा. इंग्रजी चाचणीसाठी दोन्ही फोनवर Tiny हवे.",
                        "Scam check optional hai. Dono ki consent ke baad har phone doosri awaaz locally check karega. Audio ya text save nahin hoga. Koi bhi rok sakta hai. Headset aur English check ke liye dono phones par Tiny chahiye."))
                    Text(t("Spoken language · experimental", "बोलचाल की भाषा · प्रयोगात्मक", "बोलण्याची भाषा · प्रायोगिक", "Baatcheet ki language · experimental"),
                        Modifier.semantics { heading() })
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Spoken.entries.forEach { option ->
                            FilterChip(language == option, { language = option }, { Text(option.label) },
                                enabled = !state.checkingPack)
                        }
                    }
                    state.peerLanguage?.let { choice ->
                        Text(t("Other phone", "दूसरा फ़ोन", "दुसरा फोन", "Doosra phone") + " · " + choice.label)
                    }
                    val extra = if (language == Spoken.EN) "" else " + " + language.model.label
                    Text("Tiny" + extra)
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, modifier = Modifier
                        .toggleable(state.vibrate, role = Role.Checkbox) { call?.vibration(it) }
                        .heightIn(min = 48.dp)) {
                        Checkbox(state.vibrate, null)
                        Spacer(Modifier.width(8.dp))
                        Text(t("Vibrate on warning", "चेतावनी पर कंपन", "इशारा आल्यावर कंपन", "Warning par vibration"))
                    }
                    Button(onClick = { call?.agree(language) }, enabled = state.knownRoute && !state.checkingPack &&
                        (state.peerLanguage == null || state.peerLanguage == language)) {
                        Text(if (state.checkingPack) t("Checking packs…", "पैक जाँच रहे हैं…", "पॅक तपासत आहोत…", "Packs check ho rahe hain…") else s.agree)
                    }
                } else {
                    Text(when {
                        !state.peerConsent -> t("Waiting for the other person", "दूसरे की सहमति की प्रतीक्षा", "दुसऱ्याच्या संमतीची प्रतीक्षा", "Doosre ki consent ka intezaar")
                        !state.receivingAudio -> t("Checking both audio channels…", "दोनों की आवाज़ जाँच रहे हैं…",
                            "दोन्ही बाजूंचा आवाज तपासत आहोत…", "Dono audio channels check ho rahe hain…")
                        !state.calibrated && state.heardMe -> t("Your phrase was verified. Waiting for the other voice.",
                            "आपकी आवाज़ की पुष्टि हुई। दूसरी आवाज़ की प्रतीक्षा है।", "तुमची पडताळणी झाली. दुसऱ्या आवाजाची प्रतीक्षा आहे.",
                            "Aapki phrase verify hui. Doosri awaaz ka intezaar hai.")
                        !state.host && !state.heardOther -> t(
                            "Listen while the other person reads. Your phrase will appear next.",
                            "पहले दूसरे व्यक्ति को सुनें। फिर आपका वाक्य दिखेगा।",
                            "आधी समोरच्या व्यक्तीचे वाक्य ऐका. त्यानंतर तुमचे वाक्य दिसेल.",
                            "Pehle doosre vyakti ki baat sunein. Phir aapki line dikhegi.")
                        !state.calibrated -> (if (state.repeatPhrase) t(
                            "Please read the whole phrase again, slowly", "कृपया पूरा वाक्य फिर से धीरे पढ़ें",
                            "कृपया पूर्ण वाक्य पुन्हा हळू वाचा", "Poori line phir se dheere padhein")
                        else t("Both agreed. Repeat aloud until verified", "दोनों सहमत हैं। पुष्टि तक दोहराएँ", "दोघांची संमती आहे. पडताळणी होईपर्यंत म्हणा", "Dono raazi hain. Verify hone tak bolein")) +
                            " “" + (if (state.host) FIRST_PHRASE else SECOND_PHRASE) + "”"
                        else -> strings.analysingTitle + " · " + state.localLanguage?.label + " · " + s.count + " " + state.warnings
                    }, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                }
                OutlinedButton(onClick = { call?.stopAnalysis(if (state.localConsent) Loss.WITHDRAWN else Loss.DECLINED) }) {
                    Text(if (state.localConsent) s.stop else s.decline)
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(state.muted, { call?.mute() }, { Text(t("Mute", "म्यूट", "म्यूट", "Mute")) })
                state.endpoints.forEach { endpoint ->
                    FilterChip(state.route == endpoint, { call?.select(endpoint) }, { Text(endpoint.name.toString()) })
                }
            }
        }
        if (state.link != Link.ENDING && state.warning == null) Button(onClick = {
            if (state.link == Link.CONNECTING) PeerService.cancelJoin() else call?.end()
        }, modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(CsColors.DangerStrong, CsColors.OnDanger)) { Text(s.end) }
    }

    @Composable private fun Join() {
        val t = LocalStrings.current::copyFor
        var token by remember { mutableStateOf("") }
        var granted by remember { mutableStateOf(PeerService.permitted(this)) }
        var denied by remember { mutableStateOf(false) }
        LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { granted = PeerService.permitted(this) }
        val access = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            granted = PeerService.permitted(this)
            denied = !granted
        }
        if (!BuildConfig.DESKTOP_PAIRING) {
            Text(t("Use the same trusted Wi-Fi. Create a call on one phone and scan its QR code on the other. Joining shares your network address and starts an encrypted microphone call. Voice checks are optional.",
                "एक ही भरोसेमंद वाई-फ़ाई पर एक फ़ोन से कॉल बनाएँ और दूसरे से QR स्कैन करें। जुड़ने पर नेटवर्क पता साझा होगा और माइक से एन्क्रिप्टेड कॉल शुरू होगी। जाँच वैकल्पिक है।",
                "एकाच विश्वासू वाय-फायवर एक फोन कॉल सुरू करेल व दुसरा QR स्कॅन करेल. जोडल्यावर नेटवर्क पत्ता शेअर होईल व माइकने एन्क्रिप्टेड कॉल सुरू होईल. तपासणी ऐच्छिक आहे.",
                "Same trusted Wi-Fi par ek phone se call banayein aur doosre se QR scan karein. Join se network address share hoga aur encrypted mic call shuru hogi. Check optional hai."))
        } else Text(t("Lab pairing shares your network address with the host and peer. Joining starts an encrypted microphone call.",
            "लैब में सर्वर और साथी को नेटवर्क पता दिखेगा। जुड़ने पर माइक से एन्क्रिप्टेड कॉल शुरू होगी।",
            "लॅबमध्ये सर्व्हर व साथीला नेटवर्क पत्ता दिसेल. जोडल्यावर माइकने एन्क्रिप्टेड कॉल सुरू होईल.",
            "Lab mein host aur peer network address dekhenge. Join se encrypted mic call shuru hogi."))
        if (!granted) {
            val missing = buildList {
                if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
                    add(Manifest.permission.RECORD_AUDIO)
                if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
                    add(Manifest.permission.POST_NOTIFICATIONS)
            }
            val settings = denied || missing.isEmpty()
            Button(onClick = {
                if (!settings) access.launch(missing.toTypedArray())
                else {
                    val intent = if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
                    else Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
                    runCatching { startActivity(intent) }
                }
            }, modifier = Modifier.fillMaxWidth()) {
                Text(if (settings) LocalStrings.current.help.settings else
                    t("Allow microphone and call alerts", "माइक और कॉल अलर्ट की अनुमति दें", "माइक व कॉल सूचना चालू करा", "Mic aur call alerts allow karein"))
            }
        }
        if (!BuildConfig.DESKTOP_PAIRING) {
            DirectJoin(granted, token) { token = it }
        }
        val pairing = remember(token) {
            if (BuildConfig.DESKTOP_PAIRING) {
                if (Invitation.valid(token)) Invitation(token) else null
            } else runCatching { PhonePair(PhoneTicket.parse(token)) }.getOrNull()
        }
        PrivateEditor {
            OutlinedTextField(token, { if (it.length <= 1202) token = it.trim() },
                modifier = Modifier.fillMaxWidth(),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
                label = { Text(t("Invitation", "आमंत्रण", "आमंत्रण", "Invite")) },
                singleLine = true, visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    autoCorrectEnabled = false, keyboardType = androidx.compose.ui.text.input.KeyboardType.Password))
        }
        if (token.isNotBlank() && pairing == null) Text(t("Invalid or expired invitation", "आमंत्रण गलत या समाप्त", "आमंत्रण अवैध किंवा कालबाह्य", "Invite galat ya expire ho gaya"), color = CsColors.Warn)
        Button(onClick = {
            granted = PeerService.permitted(this)
            if (granted && visible && pairing != null) {
                PeerService.join(this, pairing)
                token = ""
            }
        }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp), enabled = granted && pairing != null) {
            Text(t("Join call", "कॉल से जुड़ें", "कॉलमध्ये सामील व्हा", "Call join karein"))
        }
    }
}

@Composable
internal fun WarningNotice(warning: Warning, onKeep: () -> Unit, onStop: () -> Unit, onEnd: () -> Unit, endLabel: String? = null) {
    val strings = LocalStrings.current
    val s = remember(strings) { PilotStrings(strings) }
    Card(colors = CardDefaults.cardColors(containerColor = CsColors.DangerContainer)) {
        Column(Modifier.padding(14.dp).semantics(mergeDescendants = true) {
            liveRegion = LiveRegionMode.Assertive
            heading()
        }) {
            Text(if (warning.level == Level.DANGER) strings.check.danger else strings.check.caution,
                color = CsColors.Warn, fontWeight = FontWeight.Bold)
            Text(if (Kind.SEND_MONEY in warning.demands && warning.bypassWarning) s.warning
                else strings.reasonText(warning.reason, Kind.GIVE_CODE in warning.demands).orEmpty())
        }
    }
    val button = Modifier.fillMaxWidth().heightIn(min = 48.dp)
    Button(onClick = onKeep, modifier = button) { Text(s.keep) }
    OutlinedButton(onClick = onStop, modifier = button) { Text(s.stop) }
    Button(onClick = onEnd, modifier = button,
        colors = ButtonDefaults.buttonColors(CsColors.DangerStrong, CsColors.OnDanger)) { Text(endLabel ?: s.end) }
}
