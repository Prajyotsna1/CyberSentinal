package com.example.scamcallmonitor.gateway

import com.example.scamcallmonitor.PrivateEditor
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalFocusManager
import com.example.scamcallmonitor.detection.check.Kind
import com.example.scamcallmonitor.pilot.*
import com.example.scamcallmonitor.ui.*
import com.example.scamcallmonitor.ui.settings.copyFor
import kotlinx.coroutines.*

private class Panel { var visible = false; var drawn = false }

@Composable
internal fun GatewayPanel(link: RoutedCall, onWarning: suspend () -> Unit, end: () -> Unit) {
    val strings = LocalStrings.current
    val t = strings::copyFor
    val auto = link.auto
    val warning = link.warning
    val practice = link.mode == TrialMode.SHADOW
    val stop = t("Stop analysis", "जाँच रोकें", "तपासणी थांबवा", "Check rokein")
    val keep = t("Keep call", "कॉल जारी रखें", "कॉल सुरू ठेवा", "Call jaari rakhein")
    val mode = if (practice) t("Practice countdown", "गिनती का अभ्यास", "सराव", "Practice countdown")
        else t("Automatic hangup", "स्वचालित कटौती", "कॉल आपोआप संपवा", "Auto hangup")
    if (link.state == LinkState.IDLE) {
        var code by remember(link) { mutableStateOf("") }
        val focus = LocalFocusManager.current
        Text(t("Gateway call · Check English speech on this phone? Both voices pass through the gateway. No recordings or transcripts saved by Guard. Never share your code.",
            "गेटवे कॉल · इस फ़ोन पर अंग्रेज़ी की जाँच करें? दोनों आवाज़ें गेटवे से आती हैं। Guard आवाज़ या टेक्स्ट सेव नहीं करता। कोड साझा न करें।",
            "गेटवे कॉल · इंग्रजी संभाषण तपासायचे? दोन्ही आवाज गेटवेमधून जातात. Guard आवाज किंवा मजकूर ठेवत नाही. कोड सांगू नका.",
            "Gateway call · English speech check karein? Dono voices gateway se aati hain. Guard audio ya text save nahin karta. Code share na karein."))
        PrivateEditor {
            OutlinedTextField(code, { if (it.length <= 6 && it.all(Char::isDigit)) code = it },
                singleLine = true, visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                label = { Text(t("Private code", "निजी कोड", "खास कोड", "Private code")) })
        }
        GlowButton(t("I agree, start checks", "सहमत हूँ, जाँच शुरू करें", "संमती आहे, तपासा", "Sahmat hoon, check karein"),
            onClick = { focus.clearFocus(); link.join(code); code = "" }, enabled = code.length == 6)
        return
    }
    val status = when {
        auto.stage == EndStage.UNCONFIRMED -> t("Hangup unconfirmed. Use End call if needed.",
            "कॉल कटने की पुष्टि नहीं हुई। ज़रूरत हो तो खुद काटें।", "कॉल संपल्याची खात्री नाही. गरज असल्यास स्वतः संपवा.", "Call end confirm nahin hua.")
        auto.stage == EndStage.SUBMITTED -> t("Confirming hangup…", "कॉल कटने की जाँच…", "कॉल संपला का ते तपासत आहोत…", "Hangup check ho raha hai…")
        link.state == LinkState.ENDED -> t("Gateway call ended.", "गेटवे कॉल समाप्त।", "गेटवे कॉल संपला.", "Gateway call khatam.")
        link.state == LinkState.MISSING_PACK -> t("Checks off. Install Tiny under Offline speech for your next call.",
            "जाँच बंद है। अगली कॉल के लिए Tiny लगाएँ।", "तपासणी बंद. पुढील कॉलसाठी Tiny बसवा.", "Check band hai. Tiny install karein.")
        link.state == LinkState.UNAVAILABLE && link.loss == Loss.INCOMPLETE -> t(
            "Some speech was unclear or too long to check. Analysis stopped. Use manual controls.",
            "बात अस्पष्ट या बहुत लंबी थी। जाँच रुक गई। खुद नियंत्रण करें।",
            "बोलणे अस्पष्ट किंवा खूप लांब होते. तपासणी थांबली. स्वतः नियंत्रण करा.",
            "Baat saaf nahin thi ya bahut lambi thi. Check ruk gaya. Manual controls use karein.")
        link.state == LinkState.UNAVAILABLE && link.loss == Loss.DELAY -> t("Speech checks fell behind and stopped. Use manual controls.",
            "आवाज़ की जाँच में देरी हुई और जाँच बंद हो गई। खुद नियंत्रण करें.",
            "आवाज तपासण्यास उशीर झाला. तपासणी थांबली. स्वतः नियंत्रण करा.", "Speech check late hua aur ruk gaya. Manual controls use karein.")
        link.state == LinkState.UNAVAILABLE -> t("Checks unavailable. Use manual controls.",
            "जाँच उपलब्ध नहीं। खुद नियंत्रण करें।", "तपासणी उपलब्ध नाही. स्वतः नियंत्रण करा.", "Check uplabdh nahin hai.")
        link.state == LinkState.STOPPED && link.loss == Loss.WITHDRAWN -> t(
            "Consent withdrawn. Analysis stopped.", "सहमति वापस ली गई। जाँच बंद है।",
            "संमती मागे घेतली. तपासणी थांबली.", "Consent wapas li gayi. Check band hai.")
        link.state == LinkState.STOPPED -> t("Analysis stopped", "जाँच बंद", "तपासणी बंद", "Check band hai")
        link.state != LinkState.LIVE -> t("Waiting for the gateway and consent…", "गेटवे और सहमति की प्रतीक्षा…",
            "गेटवे व संमतीची प्रतीक्षा…", "Gateway aur consent ka intezaar…")
        else -> t("Checking remote English speech", "दूसरी ओर की अंग्रेज़ी जाँच रहे हैं", "समोरील इंग्रजी बोलणे तपासत आहोत", "Doosri taraf ki English check ho rahi hai")
    }
    Text(status, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    if (link.state !in listOf(LinkState.CONNECTING, LinkState.PAIRED, LinkState.LIVE) ||
        auto.stage == EndStage.SUBMITTED) return
    if (warning != null) {
        val display = remember(link, warning) { Panel() }
        LaunchedEffect(link, warning) { onWarning() }
        if (auto.counting) LaunchedEffect(link) {
            while (isActive) {
                withFrameNanos { link.frame(display.visible && display.drawn) }
                delay(75)
            }
        }
        Column(Modifier.fillMaxWidth().onGloballyPositioned {
            val bounds = it.boundsInWindow()
            display.visible = it.size.height > 0 && bounds.height >= it.size.height - 1 &&
                bounds.width >= it.size.width - 1
        }.drawWithContent { drawContent(); display.drawn = true }) {
            Text(strings.reasonText(warning.reason, Kind.GIVE_CODE in warning.demands)
                ?: strings.check.caution, Modifier.semantics { liveRegion = LiveRegionMode.Assertive }, color = CsColors.Warn)
            if (auto.counting) {
                val n = auto.seconds
                Text(if (practice) "$mode · $n" else t("Ending this call in $n seconds", "$n सेकंड में कॉल कटेगी",
                    "$n सेकंदांत कॉल संपेल", "$n second mein call kategi"),
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
            Button({ link.keep() }, Modifier.fillMaxWidth()) { Text(keep) }
            Button(end, Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(CsColors.DangerStrong, CsColors.OnDanger)) {
                Text(t("End now", "अभी काटें", "आत्ता संपवा", "Abhi kaatein"))
            }
            OutlinedButton({ link.close() }, Modifier.fillMaxWidth()) { Text(stop) }
        }
    } else {
        if (link.mode != null) {
            if (auto.stage == EndStage.GUIDE) {
                Text(t("A risky demand plus pressure or impersonation can trigger a 10-second timer. Errors are possible. Keep call cancels it. Practice leaves calls connected.",
                    "जोखिम भरी माँग के साथ दबाव या झूठी पहचान पर 10 सेकंड की गिनती शुरू हो सकती है। गलती संभव है। कॉल जारी रखें से रद्द करें। अभ्यास में कॉल नहीं कटती।",
                    "धोक्याची मागणी व दबाव किंवा खोटी ओळख असल्यास १० सेकंद मोजले जातात. चूक होऊ शकते. कॉल सुरू ठेवा दाबा. सरावात कॉल संपत नाही.",
                    "Risky demand aur pressure ya fake identity par 10 second timer lag sakta hai. Galti mumkin hai. Keep call se cancel karein. Practice mein call nahin kategi."))
            }
            val label = when (auto.stage) {
                EndStage.OFF -> t("Off", "बंद", "बंद", "Band")
                EndStage.GUIDE -> t("I understand, enable", "समझा, चालू करें", "समजले, सुरू करा", "Enable karein")
                EndStage.ENABLED -> t("Arm for this call", "इस कॉल पर लागू करें", "या कॉलवर लागू करा", "Is call par lagayein")
                EndStage.ARMED -> t("Armed, turn off", "चालू है, बंद करें", "सुरू आहे, बंद करा", "Chalu hai, band karein")
                else -> null
            }
            if (label != null) OutlinedButton({ if (auto.stage == EndStage.ARMED) link.keep() else link.next() }) {
                Text("$mode · $label")
            }
        }
        OutlinedButton({ link.close() }) { Text(stop) }
    }
    if (auto.stage in listOf(EndStage.KEPT, EndStage.CANCELLED, EndStage.WOULD_END))
        Text(if (auto.stage == EndStage.WOULD_END) t("Practice completed. Call still active.", "अभ्यास पूरा। कॉल चालू है।",
            "सराव पूर्ण. कॉल सुरू आहे.", "Practice poori. Call chalu hai.")
        else t("Automatic ending off for this call.", "इस कॉल के लिए अपने आप कटना बंद है।",
            "या कॉलसाठी आपोआप संपवणे बंद आहे.", "Is call ke liye auto end band hai."))
}
