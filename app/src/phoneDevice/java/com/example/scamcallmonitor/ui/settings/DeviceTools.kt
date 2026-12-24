package com.example.scamcallmonitor.ui.settings

import android.app.NotificationManager
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.scamcallmonitor.phone.*
import com.example.scamcallmonitor.ui.*

@Composable
internal fun DeviceTools() {
    val context = LocalContext.current
    val strings = LocalStrings.current
    var owner by remember { mutableStateOf(false) }
    var notices by remember { mutableStateOf(false) }
    val notifications = context.getSystemService(NotificationManager::class.java)
    fun refresh() {
        owner = context.ownsPhone()
        notices = notifications.areNotificationsEnabled() &&
            notifications.getNotificationChannel(PhoneService.CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh() }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh() }
    Card {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(strings.copyFor("Device test · Real calls", "डिवाइस परीक्षण · असली कॉल", "फोन चाचणी · खरे कॉल", "Device test · Asli calls"))
            Text(strings.copyFor("Selecting this test app as your default phone replaces incoming and ongoing call controls. Use a test phone only. Call audio is unavailable.",
                "डिफ़ॉल्ट फ़ोन चुनने पर यह ऐप कॉल के बटन बदलता है। सिर्फ़ परीक्षण फ़ोन पर आज़माएँ। कॉल की आवाज़ उपलब्ध नहीं है।",
                "डीफॉल्ट फोन निवडल्यावर हे ॲप कॉलची बटणे बदलते. फक्त चाचणी फोनवर वापरा. कॉलचा आवाज उपलब्ध नाही.",
                "Default phone chunne par call controls badlenge. Sirf test phone par use karein. Call audio uplabdh nahin hai."))
            if (!notices) {
                Button(onClick = {
                    if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                        != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                        permission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                    } else runCatching {
                        context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                    }
                }) {
                    Text(strings.copyFor("Allow call alerts", "कॉल अलर्ट की अनुमति दें", "कॉल सूचना चालू करा", "Call alerts allow karein"))
                }
            }
            if (owner) Text("✓ CyberSentinel Phone", color = CsColors.Accent)
            val service by PhoneService.bound.collectAsState()
            service?.let { phone ->
                if (owner && phone.book.calls.collectAsState().value.isNotEmpty()) {
                    Button(onClick = { phone.onBringToForeground(false) }) { Text(PhoneStrings(strings).backToCall) }
                }
            }
            if (owner && Build.VERSION.SDK_INT >= 34 && !notifications.canUseFullScreenIntent()) {
                Text(strings.copyFor("Incoming calls use notifications. Full-screen alerts are off.",
                    "आने वाली कॉल सूचना में दिखेंगी। पूर्ण स्क्रीन अलर्ट बंद हैं।",
                    "येणारे कॉल सूचनांमध्ये दिसतील. पूर्ण स्क्रीन सूचना बंद आहेत.",
                    "Incoming calls notifications mein dikhenge. Full-screen alerts off hain."))
                TextButton(onClick = { runCatching {
                    context.startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                        android.net.Uri.fromParts("package", context.packageName, null)))
                } }) { Text(strings.copyFor("Call alert settings", "कॉल अलर्ट सेटिंग", "कॉल सूचना सेटिंग", "Call alert settings")) }
            }
            Button(onClick = { context.startActivity(Intent(context, DialActivity::class.java).setAction(Intent.ACTION_DIAL)) }) {
                Text(strings.copyFor("Open dial pad for real calls", "असली कॉल के लिए डायल पैड खोलें",
                    "खऱ्या कॉलसाठी डायल पॅड उघडा", "Asli call ke liye dial pad kholein"))
            }
            val defaults = Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
            if (notices || owner) {
                OutlinedButton(onClick = { runCatching { context.startActivity(defaults) } }) {
                    Text(strings.copyFor("Default apps", "डिफ़ॉल्ट ऐप", "डीफॉल्ट ॲप", "Default apps"))
                }
            }
        }
    }
}
