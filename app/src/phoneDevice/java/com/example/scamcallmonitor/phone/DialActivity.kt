package com.example.scamcallmonitor.phone

import com.example.scamcallmonitor.protectPrivateWindow
import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.telecom.TelecomManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.scamcallmonitor.ui.*
import com.example.scamcallmonitor.ui.settings.copyFor

internal fun Context.ownsPhone() = getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_DIALER) == true

internal fun requestedDigits(request: Intent): String {
    if (request.action != Intent.ACTION_DIAL || request.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return ""
    val uri = request.data ?: return ""
    if (uri.scheme != "tel" || !uri.isOpaque || uri.fragment != null) return ""
    val input = uri.schemeSpecificPart ?: return ""
    if (input.length > 48) return ""
    return input.filterNot { it in " -()" }.takeIf(::dialable).orEmpty()
}

class DialActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        protectPrivateWindow()
        AppLanguageState.init(this)
        val digits = if (savedInstanceState == null) requestedDigits(intent) else ""
        setIntent(Intent(this, DialActivity::class.java))
        setContent {
            var owner by remember { mutableStateOf(ownsPhone()) }
            LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { owner = ownsPhone() }
            SaffronTheme {
                Box(Modifier.fillMaxSize().sentinelBackdrop()) {
                    val displayedOwner = owner
                    DialPad(digits, displayedOwner) { value ->
                        if (ownsPhone() == displayedOwner && submit(value, displayedOwner)) { finish(); true } else false
                    }
                }
            }
        }
    }

    private fun submit(value: String, owner: Boolean): Boolean {
        if (!dialable(value)) return false
        val telecom = getSystemService(TelecomManager::class.java) ?: return false
        return try {
            if (owner && ownsPhone()) {
                if (checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) return false
                // Let Telecom select its emergency path and request a phone account when needed.
                telecom.placeCall(dialIntent(value).data!!, Bundle.EMPTY)
            } else {
                val target = telecom.defaultDialerPackage ?: return false
                if (target == packageName) return false
                startActivity(dialIntent(value).setPackage(target))
            }
            true
        } catch (_: RuntimeException) { false }
    }
}

@Composable
internal fun DialPad(initial: String, owner: Boolean, submit: (String) -> Boolean) {
    val strings = LocalStrings.current
    val s = PhoneStrings(strings)
    val activity = androidx.activity.compose.LocalActivity.current
    var digits by remember { mutableStateOf(initial) }
    var failed by remember { mutableStateOf(false) }
    var sent by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        // Requiring another tap prevents late permission callbacks from placing calls.
        failed = !it
    }
    Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenTitle(s.dialPad)
        Text(digits.ifEmpty { "—" }, Modifier.fillMaxWidth().glassPanel().padding(18.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            style = MaterialTheme.typography.headlineLarge.copy(fontFeatureSettings = "tnum"))
        Pad(false) { digit ->
            val next = digits + digit
            if (next == "+" || dialable(next)) digits = next
        }
        TextButton(onClick = { digits = digits.dropLast(1) }, enabled = digits.isNotEmpty()) { Text(strings.delete) }
        if (failed) Text(s.unavailable, color = CsColors.Warn)
        GlowButton(if (owner) strings.copyFor("Place call", "कॉल करें", "कॉल करा", "Call karein") else s.open,
            onClick = {
                if (owner && activity?.checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
                    permission.launch(Manifest.permission.CALL_PHONE)
                } else if (!sent && dialable(digits)) {
                    sent = submit(digits)
                    failed = !sent
                }
            }, enabled = !sent && dialable(digits))
    }
}
