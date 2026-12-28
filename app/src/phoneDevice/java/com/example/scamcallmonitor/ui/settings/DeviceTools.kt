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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.scamcallmonitor.phone.*
import com.example.scamcallmonitor.ui.*
import com.example.scamcallmonitor.ui.help.help

@Composable
internal fun DeviceTools(guard: Boolean = false) {
    val context = LocalContext.current
    val strings = LocalStrings.current
    var owner by remember { mutableStateOf(false) }
    var notices by remember { mutableStateOf(false) }
    var askedAlerts by remember { mutableStateOf(false) }
    var askedPhone by remember { mutableStateOf(false) }
    val notifications = context.getSystemService(NotificationManager::class.java)
    val phonePermissions = listOf(android.Manifest.permission.CALL_PHONE, android.Manifest.permission.READ_PHONE_STATE)
    var missing by remember { mutableStateOf(emptyList<String>()) }
    fun refresh() {
        owner = context.ownsPhone()
        missing = phonePermissions.filter {
            context.checkSelfPermission(it) != android.content.pm.PackageManager.PERMISSION_GRANTED
        }
        notices = notifications.areNotificationsEnabled() &&
            notifications.getNotificationChannel(PhoneService.CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh() }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        askedAlerts = !it
        refresh()
    }
    Box(Modifier.fillMaxWidth().glassPanel()) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (guard) {
                Text(strings.copyFor("SIM call controls", "सिम कॉल नियंत्रण", "सिम कॉल नियंत्रण", "SIM call controls"), style = MaterialTheme.typography.titleLarge)
                Text(strings.copyFor("As your default phone, Guard replaces your call screen and warns automatically if carrier verification fails. It can’t hear SIM calls.",
                    "डिफ़ॉल्ट फ़ोन बनने पर Guard आपकी कॉल स्क्रीन बदलता है और नेटवर्क सत्यापन विफल होने पर चेतावनी देता है। यह सिम कॉल नहीं सुन सकता।",
                    "डीफॉल्ट फोन म्हणून Guard कॉल स्क्रीन बदलते आणि नेटवर्क पडताळणी अयशस्वी झाल्यास सूचना देते. ते सिम कॉल ऐकू शकत नाही.",
                    "Default phone banne par Guard call screen badlega aur carrier verification fail hone par alert dega. SIM call sun nahin sakta."))
            } else {
                Text(strings.copyFor("Device test · Real calls", "डिवाइस परीक्षण · असली कॉल", "फोन चाचणी · खरे कॉल", "Device test · Asli calls"), style = MaterialTheme.typography.titleLarge)
                Text(strings.copyFor("Selecting this test app as your default phone replaces incoming and ongoing call controls. Use a test phone only. Call audio is unavailable.",
                    "डिफ़ॉल्ट फ़ोन चुनने पर यह ऐप कॉल के बटन बदलता है। सिर्फ़ परीक्षण फ़ोन पर आज़माएँ। कॉल की आवाज़ उपलब्ध नहीं है।",
                    "डीफॉल्ट फोन निवडल्यावर हे ॲप कॉलची बटणे बदलते. फक्त चाचणी फोनवर वापरा. कॉलचा आवाज उपलब्ध नाही.",
                    "Default phone chunne par call controls badlenge. Sirf test phone par use karein. Call audio uplabdh nahin hai."))
            }
            val choose = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { refresh() }
            if (!notices) {
                Button(onClick = {
                    if (!askedAlerts && Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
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
            if (guard && notices && !owner) {
                val roles = context.getSystemService(android.app.role.RoleManager::class.java)
                if (roles.isRoleAvailable(android.app.role.RoleManager.ROLE_DIALER)) {
                    Button(onClick = {
                        runCatching { choose.launch(roles.createRequestRoleIntent(android.app.role.RoleManager.ROLE_DIALER)) }
                            .onFailure { runCatching { context.startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)) } }
                    }) {
                        Text(strings.copyFor("Choose default phone", "डिफ़ॉल्ट फ़ोन चुनें", "डीफॉल्ट फोन निवडा", "Default phone chunein"))
                    }
                }
            }
            if (owner) Text("✓ " + stringResource(com.example.scamcallmonitor.R.string.app_name), color = CsColors.Accent)
            if (guard && owner && missing.isNotEmpty()) {
                val grants = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
                    refresh()
                    askedPhone = missing.isNotEmpty()
                }
                Button(onClick = {
                    if (!askedPhone) grants.launch(missing.toTypedArray())
                    else runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        android.net.Uri.fromParts("package", context.packageName, null))) }
                }) {
                    Text(if (askedPhone) strings.help.settings else strings.copyFor("Allow phone controls", "कॉल नियंत्रण की अनुमति दें", "कॉल नियंत्रणासाठी परवानगी द्या",
                        "Phone controls allow karein"))
                }
            }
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
                Text(if (guard) strings.copyFor("Open dial pad", "डायल पैड खोलें", "डायल पॅड उघडा", "Dial pad kholein")
                    else strings.copyFor("Open dial pad for real calls", "असली कॉल के लिए डायल पैड खोलें",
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
