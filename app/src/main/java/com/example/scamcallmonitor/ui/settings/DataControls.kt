package com.example.scamcallmonitor.ui.settings

import android.app.ActivityManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import com.example.scamcallmonitor.ui.*
import com.example.scamcallmonitor.ui.help.help
import com.example.scamcallmonitor.ui.history.SummaryStrings

internal class DataStrings(s: AppStrings) {
    private val language = s
    private fun local(en: String, hi: String, mr: String, hinglish: String) = when (language) {
        AppStrings.HI -> hi
        AppStrings.MR -> mr
        AppStrings.HINGLISH -> hinglish
        else -> en
    }

    val title = local("Privacy and data", "निजता और डेटा", "गोपनीयता आणि डेटा", "Privacy aur data")
    val unsaved = local(
        "Home clears an unsaved check after 15 minutes of inactivity. Leaving Home clears it right away. Practice answers disappear when you leave Practice.",
        "होम पर 15 मिनट तक कुछ न करने या होम छोड़ने पर बिना सहेजी जाँच मिट जाती है। अभ्यास से बाहर आते ही जवाब मिट जाते हैं।",
        "होमवर १५ मिनिटे काही न केल्यास किंवा होम सोडल्यास जतन न केलेली तपासणी मिटते. सरावातून बाहेर पडताच उत्तरे मिटतात.",
        "Home par 15 minute kuch na karne par ya Home chhodte hi unsaved check mit jaata hai. Practice chhodte hi jawaab mit jaate hain."
    )
    val deleteAll = local("Delete all app data", "ऐप का सारा डेटा मिटाएँ", "ॲपचा सर्व डेटा मिटवा", "App ka saara data mitaayein")
    val scope = local(
        "This permanently removes saved checks, older records, drafts, settings, keys, cached files and downloaded packs from this app. The app will close. Copies outside this app will stay where they are.",
        "सहेजी हुई जाँचें, पुराने रिकॉर्ड, ड्राफ़्ट, सेटिंग, कुंजियाँ, कैश और डाउनलोड किए गए पैक हमेशा के लिए मिट जाएँगे। ऐप बंद हो जाएगा। ऐप के बाहर की कॉपियाँ बनी रहेंगी।",
        "जतन केलेल्या तपासण्या, जुन्या नोंदी, मसुदे, सेटिंग्ज, किल्ल्या, कॅशे आणि डाउनलोड केलेले पॅक कायमचे हटतील. ॲप बंद होईल. ॲपबाहेरील प्रती तशाच राहतील.",
        "Save ki hui jaanch, puraane record, drafts, settings, keys, cache aur download kiye pack hamesha ke liye mit jaayenge. App band ho jaayega. App ke baahar ki copies rahengi."
    )
    val confirm = local("Delete permanently", "हमेशा के लिए मिटाएँ", "कायमचे मिटवा", "Hamesha ke liye mitaayein")
    val failed = local("Android couldn’t start deletion. Try again or clear storage in Android settings.",
        "डेटा मिटाना शुरू नहीं हुआ। फिर कोशिश करें या Android सेटिंग में स्टोरेज साफ़ करें।",
        "डेटा मिटवणे सुरू झाले नाही. पुन्हा प्रयत्न करा किंवा Android सेटिंग्जमधून स्टोरेज साफ करा.",
        "Data mitana shuru nahin hua. Phir koshish karein ya Android settings mein storage clear karein.")
}

@Composable
private fun PrivacyDetail(icon: ImageVector, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, null, Modifier.padding(top = 1.dp).size(19.dp), tint = CsColors.TextMuted)
        Text(text, color = CsColors.TextSecondary, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
internal fun DataControls() {
    val context = LocalContext.current
    // Android clears this package's private storage, grants and Keystore namespace, then stops it.
    // Do not pre-delete files or settings if the platform refuses the request.
    DataControls { context.getSystemService(ActivityManager::class.java)?.clearApplicationUserData() == true }
}

@Composable
internal fun DataControls(requestErase: () -> Boolean) {
    val s = LocalStrings.current
    val copy = remember(s) { DataStrings(s) }
    var reviewing by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().glassPanel(CsColors.Safe).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SectionTitle(copy.title, Icons.Outlined.Lock, CsColors.Safe)
        PrivacyDetail(Icons.Outlined.Smartphone, s.help.privacy)
        PrivacyDetail(Icons.Outlined.Timer, copy.unsaved)
        val summary = remember(s) { SummaryStrings(s) }
        PrivacyDetail(Icons.Outlined.BookmarkBorder, summary.privacy)
        PrivacyDetail(Icons.Outlined.FolderOpen, summary.preserve)
        HorizontalDivider()
        OutlinedButton(onClick = { reviewing = true },
            border = BorderStroke(1.dp, CsColors.Danger.copy(alpha = .55f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = CsColors.Danger),
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
            Icon(Icons.Outlined.DeleteOutline, null, Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(copy.deleteAll)
        }
    }
    if (!reviewing) return
    // A rotation, background process loss or tab change must never confirm a pending request.
    var requested by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    fun cancel() { if (!requested) reviewing = false }
    Dialog(onDismissRequest = ::cancel, properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn)) {
        Surface(shape = RoundedCornerShape(28.dp), color = CsColors.Surface) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(Modifier.align(Alignment.CenterHorizontally)) { IconTile(Icons.Outlined.DeleteForever, CsColors.Danger) }
                Text(copy.deleteAll, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
                Text(copy.scope, color = CsColors.TextSecondary)
                AccountResetNotice()
                if (failed) Text(copy.failed, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = CsColors.Warn)
                OutlinedButton(onClick = ::cancel, enabled = !requested, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(s.cancel)
                }
                Button(onClick = {
                    if (!requested) {
                        requested = true
                        failed = try { !requestErase() } catch (_: RuntimeException) { true }
                        if (failed) requested = false
                    }
                }, enabled = !requested, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = CsColors.DangerStrong, contentColor = CsColors.OnDanger)) {
                    Text(copy.confirm)
                }
            }
        }
    }
}
