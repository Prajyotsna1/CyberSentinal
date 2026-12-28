package com.example.scamcallmonitor.phone

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.scamcallmonitor.PrivateEditor
import com.example.scamcallmonitor.detection.check.*
import com.example.scamcallmonitor.ui.*
import com.example.scamcallmonitor.ui.settings.copyFor
import kotlinx.coroutines.*

/** Bound to one active line. Drop the entire editor on lock, hold, line change or background. */
@Composable
internal fun InCallCheck() {
    val s = LocalStrings.current
    val t = s::copyFor
    var open by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { open = false }
    OutlinedButton(onClick = { open = !open }) {
        Text(if (open) t("Close and clear", "बंद करके मिटाएँ", "बंद करून पुसा", "Close aur clear karein")
            else t("Check caller’s words", "कॉलर के शब्द जाँचें", "कॉलरचे शब्द तपासा", "Caller ke words check karein"))
    }
    if (!open) return
    var selected by remember { mutableStateOf(emptySet<Kind>()) }
    var words by remember { mutableStateOf("") }
    Text(t("Select what you heard or type a phrase. No listening. Leave out codes and personal details.",
        "जो सुना उसे चुनें या लिखें। ऐप सुन नहीं रहा। कोड और निजी जानकारी न लिखें।",
        "जे ऐकले ते निवडा किंवा लिहा. ॲप ऐकत नाही. कोड व खासगी माहिती लिहू नका.",
        "Jo suna woh chunein ya likhein. App sun nahin raha. Codes aur personal details mat likhein."))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(
            Kind.GIVE_CODE to t("Asked for OTP", "OTP माँगा", "OTP मागितला", "OTP maanga"),
            Kind.SEND_MONEY to t("Send money", "पैसे भेजें", "पैसे पाठवा", "Paise bhejo"),
            Kind.SHARE_SCREEN to t("Share screen", "स्क्रीन साझा करें", "स्क्रीन शेअर करा", "Screen share karo"),
            Kind.URGENCY to t("Urgent", "तुरंत", "लगेच", "Abhi")
        ).forEach { (kind, label) ->
            FilterChip(kind in selected, {
                selected = if (kind in selected) selected - kind else selected + kind
            }, { Text(label) })
        }
    }
    PrivateEditor {
        OutlinedTextField(words, { words = it.take(400).filterNot(Char::isDigit) },
            label = { Text(t("Caller’s phrase", "कॉलर का वाक्य", "कॉलरचे वाक्य", "Caller ki baat")) },
            modifier = Modifier.fillMaxWidth(), maxLines = 2, keyboardOptions = KeyboardOptions(autoCorrectEnabled = false))
    }
    if (selected.isEmpty() && words.isBlank()) return
    val snapshot = words
    val choices = selected
    val result by key(snapshot, choices) {
        produceState<Pair<Decision, Boolean>?>(null) {
            if (snapshot.isNotBlank()) delay(220)
            value = withContext(Dispatchers.Default) {
                val items = buildList {
                    if (choices.isNotEmpty()) add(Evidence("taps", Source.MANUAL, choices.map {
                        Fact("taps", Source.MANUAL, it, 0L)
                    }))
                    if (snapshot.isNotBlank()) add(EvidenceReader.message(snapshot, "phrase", Source.MANUAL, 0L))
                }
                Detector.evaluate(items) to items.any { item -> item.facts.any { it.kind == Kind.GIVE_CODE } }
            }
        }
    }
    result?.let { (decision, code) ->
        val title = when (decision.level) {
            Level.DANGER -> s.check.danger
            Level.CAUTION -> s.check.caution
            Level.UNABLE -> s.check.unable
            Level.NO_CLEAR_WARNING -> t("No clear warning. Verify independently.", "स्पष्ट चेतावनी नहीं। खुद पुष्टि करें।",
                "स्पष्ट इशारा नाही. स्वतः खात्री करा.", "Clear warning nahin. Khud verify karein.")
        }
        Column(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = CsColors.Warn)
            s.reasonText(decision.reason, code)?.let { Text(it) }
        }
    }
}
