package com.example.scamcallmonitor.gateway

import com.example.scamcallmonitor.PrivateEditor
import android.telephony.TelephonyManager
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.semantics.*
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
    var taskJob by remember { mutableStateOf<Job?>(null) }
    val status = rememberReadiness(config)
    val failed = t("Gateway unavailable. Check settings or use your normal phone.",
        "गेटवे उपलब्ध नहीं है। सेटिंग जाँचें या सामान्य फ़ोन इस्तेमाल करें।",
        "गेटवे उपलब्ध नाही. सेटिंग तपासा किंवा सामान्य फोन वापरा.", "Gateway nahin mila. Settings check karein.")
    fun perform(task: suspend () -> Unit) {
        if (busy) return
        busy = true
        message = ""
        taskJob = scope.launch(start = CoroutineStart.LAZY) {
            try { task() } catch (e: CancellationException) { throw e }
            catch (_: Exception) { message = failed }
            finally { if (taskJob === coroutineContext.job) busy = false }
        }
        taskJob?.start()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        perform { config = withContext(Dispatchers.IO) { Connection.load(context) } }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        taskJob?.cancel()
        taskJob = null
        busy = false
        editing = false
        pending = null
        destination = ""
    }
    val active = config
    Box(Modifier.fillMaxWidth().glassPanel()) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(t("Private voice gateway", "निजी वॉइस गेटवे", "खास व्हॉइस गेटवे", "Private voice gateway"),
                Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            Text(t("Optional. Only calls routed through the gateway can be analysed. Twilio carries both voices. The gateway sends audio to this phone for local checks after both people agree. Charges may apply. Never use this for emergencies.",
                "वैकल्पिक। सिर्फ़ गेटवे कॉल की जाँच होती है। Twilio दोनों आवाज़ें ले जाता है। सहमति के बाद गेटवे ऑडियो इस फ़ोन पर भेजता है। शुल्क लग सकता है। आपातकाल में इस्तेमाल न करें।",
                "ऐच्छिक. फक्त गेटवे कॉल तपासता येतात. Twilio दोन्ही आवाज वाहते. संमतीनंतर गेटवे आवाज या फोनवर पाठवतो. शुल्क लागू शकते. आणीबाणीसाठी वापरू नका.",
                "Sirf gateway calls check hongi. Twilio dono awaazein carry karta hai. Consent ke baad audio is phone par aata hai. Charges lag sakte hain. Emergency mein use na karein."))
            if (active != null) GatewayChecklist(status, compact = false)
            else Text(t("Free options need no gateway. Use Guard’s in-call word check, or Pilot on a second phone with everyone’s permission.",
                "मुफ़्त विकल्पों को गेटवे नहीं चाहिए। कॉल में शब्द खुद जाँचें या सबकी सहमति से दूसरे फ़ोन पर Pilot इस्तेमाल करें।",
                "मोफत पर्यायांसाठी गेटवे लागत नाही. कॉलवर शब्द स्वतः तपासा किंवा सर्वांच्या संमतीने दुसऱ्या फोनवर Pilot वापरा.",
                "Free options ke liye gateway nahin chahiye. Guard mein words check karein ya sabki permission se doosre phone par Pilot use karein."))
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (active == null) {
                GlowButton(t("Connect gateway", "गेटवे जोड़ें", "गेटवे जोडा", "Gateway jodein"),
                    onClick = { editing = true }, enabled = !busy)
            } else {
                Text(active.origin + " · " + active.number)
                Text(t("Give callers this gateway number. Choose Guard as your default phone and install Tiny under Offline speech. Answer, then enter the private code in Guard.",
                    "कॉलर को यह गेटवे नंबर दें। Guard को डिफ़ॉल्ट फ़ोन चुनें और Tiny लगाएँ। कॉल उठाकर Guard में निजी कोड डालें।",
                    "कॉलरला हा नंबर द्या. Guard डीफॉल्ट फोन निवडा आणि Tiny बसवा. कॉल उचलून Guard मध्ये खास कोड टाका.",
                    "Caller ko yeh gateway number dein. Guard default karein aur Tiny lagayein. Answer karke Guard mein private code daalein."))
                OutlinedButton(enabled = !busy, onClick = {
                    perform {
                        val remote = active.verify()
                        check(active.samePair(remote))
                        withContext(Dispatchers.IO) { Connection.save(context, remote) }
                        config = remote
                        message = t("Gateway reached. No call placed.", "गेटवे उपलब्ध है। कोई कॉल नहीं की।",
                            "गेटवे उपलब्ध. कॉल केला नाही.", "Gateway mila. Call nahin ki.")
                    }
                }) { Text(t("Test connection", "कनेक्शन जाँचें", "जोडणी तपासा", "Connection check karein")) }
                if (active.outbound) {
                    PrivateEditor {
                        OutlinedTextField(destination, { if (it.length <= 32) destination = it }, singleLine = true,
                            label = { Text(t("Approved destination (+country code)", "अनुमत नंबर (+देश कोड)",
                                "मंजूर नंबर (+देश कोड)", "Approved number (+country code)")) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
                    }
                    Button(enabled = !busy && status?.ready == true && destination.isNotBlank(), onClick = {
                        val target = runCatching { validRuleNumber(destination)?.takeUnless {
                            it == active.number || context.getSystemService(TelephonyManager::class.java).isEmergencyNumber(it)
                        } }.getOrNull()
                        if (target == null) message = failed else perform {
                            val check = localReadiness(context, active, target)
                            when {
                                !check.rulesPermit -> message = t(
                                    "Number rules prevent speech checks for this call. Use your normal phone.",
                                    "नंबर के नियमों के कारण वाणी जाँच बंद है। सामान्य फ़ोन इस्तेमाल करें।",
                                    "क्रमांकाच्या नियमांमुळे संभाषण तपासता येत नाही. सामान्य फोन वापरा.",
                                    "Number rules ke kaaran speech check band hai. Normal phone use karein.")
                                !check.ready -> message = failed
                                else -> pending = target
                            }
                        }
                    }) { Text(t("Request callback", "कॉलबैक माँगें", "कॉलबॅक मागवा", "Callback maangein")) }
                }
                OutlinedButton(enabled = !busy, onClick = {
                    perform {
                        withContext(Dispatchers.IO) { Connection.save(context, null) }
                        config = null
                    }
                }) { Text(t("Remove gateway", "गेटवे हटाएँ", "गेटवे काढा", "Gateway hatayein")) }
            }
            if (!editing && message.isNotEmpty()) Text(message, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
    }
    val secure = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn)
    if (editing) {
        var origin by remember { mutableStateOf("") }
        var key by remember { mutableStateOf("") }
        AlertDialog(onDismissRequest = { editing = false }, properties = secure,
            title = { Text(t("Trusted server", "विश्वसनीय सर्वर", "विश्वसनीय सर्व्हर", "Trusted server")) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrivateEditor {
                        OutlinedTextField(origin, { origin = it.trim().take(253) }, singleLine = true,
                            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri),
                            label = { Text("https://voice.example.org") })
                    }
                    PrivateEditor {
                        OutlinedTextField(key, { key = it.trim().take(64) }, singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            label = { Text(t("Device token", "डिवाइस टोकन", "डिव्हाइस टोकन", "Device token")) })
                    }
                    if (message.isNotEmpty()) Text(message, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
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
        text = { Text(t("The gateway will call you, then connect you to $target. Charges may apply. Speech checks require both people to agree and may stop.",
            "गेटवे आपको कॉल करके $target से जोड़ेगा। शुल्क लग सकता है। जाँच के लिए दोनों की सहमति चाहिए और जाँच रुक सकती है।",
            "गेटवे तुम्हाला कॉल करून $target शी जोडेल. शुल्क लागू शकते. तपासणीला दोघांची संमती हवी आणि तपासणी थांबू शकते.",
            "Gateway aapko call karke $target se jodega. Charges lag sakte hain. Check ke liye dono ka consent chahiye aur checks ruk sakte hain.")) },
        dismissButton = { TextButton({ pending = null }) { Text(s.cancel) } },
        confirmButton = { Button(enabled = !busy && status?.ready == true, onClick = {
            pending = null
            perform {
                verifyCallback(active, local = {
                    val saved = withContext(Dispatchers.IO) { Connection.load(context) }
                    check(active.samePair(saved) && saved?.outbound == true)
                    localReadiness(context, saved, target)
                })
                currentCoroutineContext().ensureActive()
                active.callback(target)
                destination = ""
                message = t("Answer the gateway call.", "गेटवे कॉल उठाएँ।", "गेटवे कॉल उचला.", "Gateway call uthayein.")
            }
        }) { Text(t("Call me", "मुझे कॉल करें", "मला कॉल करा", "Call karein")) } })
}
