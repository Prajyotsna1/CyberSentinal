package com.example.scamcallmonitor.gateway

import android.telephony.TelephonyManager
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.scamcallmonitor.phone.ownsPhone
import com.example.scamcallmonitor.screening.validRuleNumber
import com.example.scamcallmonitor.ui.*
import com.example.scamcallmonitor.ui.settings.copyFor
import kotlinx.coroutines.*

@Composable
internal fun GatewaySettings() {
    val context = LocalContext.current
    val s = LocalStrings.current
    val t = s::copyFor
    val scope = rememberCoroutineScope()
    var config by remember { mutableStateOf<Connection?>(null) }
    var editing by remember { mutableStateOf(false) }
    var destination by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var dialler by remember { mutableStateOf(false) }
    val failed = t("Gateway unavailable. Check settings or use your normal phone.",
        "गेटवे उपलब्ध नहीं है। सेटिंग जाँचें या सामान्य फ़ोन इस्तेमाल करें।",
        "गेटवे उपलब्ध नाही. सेटिंग तपासा किंवा सामान्य फोन वापरा.", "Gateway nahin mila. Settings check karein.")
    fun perform(task: suspend () -> Unit) {
        if (busy) return
        busy = true
        message = ""
        scope.launch {
            try { task() } catch (e: CancellationException) { throw e }
            catch (_: Exception) { message = failed }
            finally { busy = false }
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        dialler = context.ownsPhone()
        perform { config = withContext(Dispatchers.IO) { Connection.load(context) } }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        editing = false
        pending = null
        destination = ""
    }
    val active = config
    Card {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(t("Private voice gateway", "निजी वॉइस गेटवे", "खास व्हॉइस गेटवे", "Private voice gateway"),
                style = MaterialTheme.typography.titleMedium)
            Text(t("Optional. Only calls routed through the gateway can be analysed. Twilio carries both voices. The gateway sends audio to this phone for local checks after both people agree. Charges may apply. Never use this for emergencies.",
                "वैकल्पिक। सिर्फ़ गेटवे कॉल की जाँच होती है। Twilio दोनों आवाज़ें ले जाता है। सहमति के बाद गेटवे ऑडियो इस फ़ोन पर भेजता है। शुल्क लग सकता है। आपातकाल में इस्तेमाल न करें।",
                "ऐच्छिक. फक्त गेटवे कॉल तपासता येतात. Twilio दोन्ही आवाज वाहते. संमतीनंतर गेटवे आवाज या फोनवर पाठवतो. शुल्क लागू शकते. आणीबाणीसाठी वापरू नका.",
                "Sirf gateway calls check hongi. Twilio dono awaazein carry karta hai. Consent ke baad audio is phone par aata hai. Charges lag sakte hain. Emergency mein use na karein."))
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (active == null) {
                Button(onClick = { editing = true }, enabled = !busy) {
                    Text(t("Connect gateway", "गेटवे जोड़ें", "गेटवे जोडा", "Gateway jodein"))
                }
            } else {
                Text(active.origin + " · " + active.number)
                Text(t("Give callers this gateway number. Choose Guard as your default phone and install Tiny under Offline speech. Answer, then enter the private code in Guard.",
                    "कॉलर को यह गेटवे नंबर दें। Guard को डिफ़ॉल्ट फ़ोन चुनें और Tiny लगाएँ। कॉल उठाकर Guard में निजी कोड डालें।",
                    "कॉलरला हा नंबर द्या. Guard डीफॉल्ट फोन निवडा आणि Tiny बसवा. कॉल उचलून Guard मध्ये खास कोड टाका.",
                    "Caller ko yeh gateway number dein. Guard default karein aur Tiny lagayein. Answer karke Guard mein private code daalein."))
                if (active.outbound) {
                    OutlinedTextField(destination, { if (it.length <= 32) destination = it }, singleLine = true,
                        label = { Text(t("Approved destination (+country code)", "अनुमत नंबर (+देश कोड)",
                            "मंजूर नंबर (+देश कोड)", "Approved number (+country code)")) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
                    Button(enabled = !busy && dialler && destination.isNotBlank(), onClick = {
                        val target = runCatching { validRuleNumber(destination)?.takeUnless {
                            it == active.number || context.getSystemService(TelephonyManager::class.java).isEmergencyNumber(it)
                        } }.getOrNull()
                        if (target != null) pending = target else message = failed
                    }) { Text(t("Request callback", "कॉलबैक माँगें", "कॉलबॅक मागवा", "Callback maangein")) }
                }
                OutlinedButton(enabled = !busy, onClick = {
                    perform {
                        withContext(Dispatchers.IO) { Connection.save(context, null) }
                        config = null
                    }
                }) { Text(t("Remove gateway", "गेटवे हटाएँ", "गेटवे काढा", "Gateway hatayein")) }
            }
            if (message.isNotEmpty()) Text(message)
        }
    }
    val secure = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn)
    if (editing) {
        var origin by remember { mutableStateOf("") }
        var key by remember { mutableStateOf("") }
        AlertDialog(onDismissRequest = { editing = false }, properties = secure,
            title = { Text(t("Trusted server", "विश्वसनीय सर्वर", "विश्वसनीय सर्व्हर", "Trusted server")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(origin, { origin = it.trim().take(253) }, singleLine = true,
                        label = { Text("https://voice.example.org") })
                    OutlinedTextField(key, { key = it.trim().take(64) }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        label = { Text(t("Device token", "डिवाइस टोकन", "डिव्हाइस टोकन", "Device token")) })
                    if (message.isNotEmpty()) Text(message)
                }
            }, dismissButton = { TextButton({ editing = false }) { Text(s.cancel) } },
            confirmButton = { Button(enabled = !busy && validOrigin(origin) && key.matches(Regex("[a-f0-9]{64}")),
                onClick = {
                    val host = origin
                    val secret = key
                    perform {
                        val verified = Connection.provision(host, secret)
                        require(validRuleNumber(verified.number) == verified.number)
                        withContext(Dispatchers.IO) { Connection.save(context, verified) }
                        config = verified
                        editing = false
                    }
                }) { Text(t("Verify and save", "जाँचें और सहेजें", "तपासून जतन करा", "Verify aur save")) } })
    }
    val target = pending
    if (target != null && active != null) AlertDialog(onDismissRequest = { pending = null }, properties = secure,
        text = { Text(t("The gateway will call you, then connect you to $target. Charges may apply.",
            "गेटवे आपको कॉल करके $target से जोड़ेगा। शुल्क लग सकता है।",
            "गेटवे तुम्हाला कॉल करून $target शी जोडेल. शुल्क लागू शकते.",
            "Gateway aapko call karke $target se jodega. Charges lag sakte hain.")) },
        dismissButton = { TextButton({ pending = null }) { Text(s.cancel) } },
        confirmButton = { Button({
            pending = null
            perform {
                active.callback(target)
                destination = ""
                message = t("Answer the gateway call.", "गेटवे कॉल उठाएँ।", "गेटवे कॉल उचला.", "Gateway call uthayein.")
            }
        }) { Text(t("Call me", "मुझे कॉल करें", "मला कॉल करा", "Call karein")) } })
}
