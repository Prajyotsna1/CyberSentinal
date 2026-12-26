package com.example.scamcallmonitor.pilot

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.scamcallmonitor.ui.LocalStrings
import com.example.scamcallmonitor.ui.settings.copyFor
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

@Composable
internal fun TrialDisclosure(mode: TrialMode) {
    val t = LocalStrings.current::copyFor
    Text(if (mode == TrialMode.SHADOW)
        t("Practice countdown only. This test cannot end the call automatically.",
            "सिर्फ़ अभ्यास है। कॉल अपने आप नहीं कटेगी।", "फक्त सराव आहे. कॉल आपोआप संपणार नाही.",
            "Sirf practice hai. Call apne aap nahin kategi.")
    else t("This test allows an optional automatic hangup after a scam warning and a 10-second countdown. Either person can stop analysis to cancel.",
        "इस परीक्षण में चेतावनी और 10 सेकंड बाद कॉल अपने आप कट सकती है। कोई भी जाँच रोककर इसे रद्द कर सकता है।",
        "या चाचणीत इशाऱ्यानंतर १० सेकंदांनी कॉल आपोआप संपू शकतो. कोणीही तपासणी थांबवून हे रद्द करू शकते.",
        "Is test mein warning ke 10 second baad call apne aap kat sakti hai. Koi bhi check rok kar ise cancel kar sakta hai."))
}

@Composable
internal fun AutoControls(state: PeerView, call: PeerService?) {
    val t = LocalStrings.current::copyFor
    val practice = state.trial == TrialMode.SHADOW
    val status = when (state.auto.stage) {
        EndStage.CONFIRMED -> t("Call ended automatically.", "कॉल अपने आप कट गई।", "कॉल आपोआप संपला.", "Call apne aap kat gayi.")
        EndStage.UNCONFIRMED -> t("Couldn't confirm hangup. Check the call and end it manually if needed.",
            "कॉल कटने की पुष्टि नहीं हुई। ज़रूरत हो तो खुद काटें।", "कॉल संपल्याची खात्री नाही. गरज असल्यास स्वतः संपवा.",
            "Call katne ki pushti nahin hui. Zaroorat ho to khud kaatein.")
        EndStage.SUBMITTED -> t("Checking whether the call ended…", "कॉल कटने की जाँच…", "कॉल संपला का हे तपासत आहोत…", "Call end check ho raha hai…")
        EndStage.WOULD_END -> t("Practice complete. The call is still active.", "अभ्यास पूरा। कॉल चालू है।",
            "सराव पूर्ण. कॉल सुरू आहे.", "Practice poori. Call chal rahi hai.")
        EndStage.KEPT, EndStage.CANCELLED -> t("Automatic ending is off for this call.", "इस कॉल के लिए अपने आप कटना बंद है।",
            "या कॉलसाठी आपोआप संपवणे बंद आहे.", "Is call ke liye auto end band hai.")
        else -> null
    }
    if (status != null) {
        Text(status, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        return
    }
    if (state.warning != null || call == null || !state.calibrated) return
    if (!state.canArm) {
        Text(if (state.trialActor)
            t("Automatic ending is off. A current approval, matching language and route, and live audio on both phones are required.",
                "अपने आप कटना बंद है। मान्य मंज़ूरी, सही भाषा और ऑडियो रूट और दोनों फ़ोन पर आवाज़ चाहिए।",
                "आपोआप संपवणे बंद आहे. वैध मंजुरी, जुळणारी भाषा व ऑडिओ मार्ग आणि दोन्ही फोनवर आवाज आवश्यक आहे.",
                "Auto end band hai. Valid approval, matching language aur route aur dono phones par live audio chahiye.")
        else t("Only the other tester can arm this trial. Stop analysis to withdraw.",
            "सिर्फ़ दूसरा परीक्षक यह सुविधा चालू कर सकता है। मना करने के लिए जाँच रोकें।",
            "फक्त दुसरी व्यक्ती हे सुरू करू शकते. संमती मागे घेण्यासाठी तपासणी थांबवा.",
            "Sirf doosra tester ise chalu kar sakta hai. Consent hatane ke liye check rokein."))
        return
    }
    val name = if (practice) t("Practice countdown", "उलटी गिनती का अभ्यास", "उलट मोजण्याचा सराव", "Practice countdown")
    else t("Automatic hangup", "कॉल अपने आप काटें", "कॉल आपोआप संपवा", "Auto hangup")
    when (state.auto.stage) {
        EndStage.OFF -> OutlinedButton({ call.guide() }) { Text(name + " · " + t("Off", "बंद", "बंद", "Band")) }
        EndStage.GUIDE -> {
            TrialDisclosure(requireNotNull(state.trial))
            Text(t("A demand for money, secrets or screen access plus pressure or impersonation can start the timer. Mistakes are possible. Keep call cancels it for this call. End now hangs up immediately.",
                "पैसे, कोड या स्क्रीन की माँग के साथ दबाव या झूठी पहचान पर गिनती शुरू हो सकती है। गलती संभव है। कॉल जारी रखें से गिनती रुकती है। अभी काटें से कॉल कटती है।",
                "पैसे, कोड किंवा स्क्रीनची मागणी आणि दबाव किंवा खोटी ओळख असल्यास उलट मोजणी सुरू होऊ शकते. चूक होऊ शकते. कॉल सुरू ठेवा दाबून ती रद्द करा. आत्ता संपवा दाबल्यास कॉल संपतो.",
                "Paise, code ya screen ki maang ke saath dabaav ya jhoothi pehchaan par timer chal sakta hai. Galti ho sakti hai. Keep call se cancel karein. End now se call turant kategi."))
            Button({ call.enable() }) { Text(t("I understand, enable", "समझ गया, चालू करें", "समजले, सुरू करा", "Samajh gaya, enable karein")) }
        }
        EndStage.ENABLED -> Button({ call.arm() }) {
            Text(name + " · " + t("Arm for this call", "इस कॉल पर लागू करें", "या कॉलवर लागू करा", "Is call par lagayein"))
        }
        EndStage.ARMED -> OutlinedButton({ call.keep() }) {
            Text(name + " · " + t("Armed, turn off", "चालू है, बंद करें", "सुरू आहे, बंद करा", "Chalu hai, band karein"))
        }
        else -> Unit
    }
}

private class Display {
    var drawn = false
    var visible = false
}

@Composable
internal fun CallWarning(state: PeerView, call: PeerService?) {
    val t = LocalStrings.current::copyFor
    val display = remember(call) { Display() }
    val pending = state.auto.counting
    if (pending) LaunchedEffect(call) {
        while (isActive) {
            withFrameNanos { call?.warningFrame(display.drawn && display.visible) }
            delay(80)
        }
    }
    Column(Modifier.fillMaxWidth().onGloballyPositioned {
        val bounds = it.boundsInWindow()
        display.visible = it.size.height > 0 && bounds.height >= it.size.height - 1 &&
            bounds.width >= it.size.width - 1
    }.drawWithContent {
        drawContent()
        display.drawn = true
    }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (pending) {
            val n = state.auto.seconds
            Text(when {
                state.trial == TrialMode.SHADOW -> t("Practice only · $n", "सिर्फ़ अभ्यास · $n", "फक्त सराव · $n", "Sirf practice · $n")
                n == 0 -> t("Rechecking before hangup…", "फिर से जाँच रहे हैं…", "पुन्हा तपासत आहोत…", "Phir se check ho raha hai…")
                else -> t("Ending this call in $n seconds", "$n सेकंड में कॉल कटेगी", "$n सेकंदांत कॉल संपेल", "$n second mein call kategi")
            }, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, fontWeight = FontWeight.Bold)
        }
        WarningNotice(requireNotNull(state.warning), onKeep = { call?.keep() },
            onStop = { call?.stopAnalysis(Loss.WITHDRAWN) }, onEnd = { call?.end() },
            endLabel = if (pending) t("End now", "अभी काटें", "आत्ता संपवा", "Abhi kaatein") else null)
    }
}
