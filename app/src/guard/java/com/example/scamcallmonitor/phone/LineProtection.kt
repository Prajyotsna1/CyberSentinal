package com.example.scamcallmonitor.phone

import android.app.KeyguardManager
import android.app.NotificationManager
import android.telecom.Call
import android.telecom.TelecomManager
import android.telephony.TelephonyManager
import androidx.activity.compose.LocalActivity
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import com.example.scamcallmonitor.gateway.Connection
import com.example.scamcallmonitor.gateway.GatewayPanel
import com.example.scamcallmonitor.gateway.RoutedCall
import com.example.scamcallmonitor.screening.*
import com.example.scamcallmonitor.ui.*
import com.example.scamcallmonitor.ui.settings.copyFor
import kotlinx.coroutines.*

internal enum class CallerNotice { BLOCK_MATCH, VERIFICATION_FAILED }

internal fun notice(rule: Rule?, screening: Boolean, failed: Boolean, protected: Boolean): CallerNotice? = when {
    protected || rule == Rule.ALLOW -> null
    screening && rule == Rule.BLOCK -> CallerNotice.BLOCK_MATCH
    failed -> CallerNotice.VERIFICATION_FAILED
    else -> null
}

internal fun CallerNotice.message(strings: AppStrings): String {
    val t = strings::copyFor
    return when (this) {
        CallerNotice.BLOCK_MATCH -> t("This number is on your block list. Caller ID can be spoofed.",
            "यह नंबर आपकी ब्लॉक सूची में है। नंबर नकली भी हो सकता है।",
            "हा नंबर ब्लॉक यादीत आहे. नंबर बनावट असू शकतो.", "Yeh number block list mein hai. Caller ID fake ho sakti hai.")
        CallerNotice.VERIFICATION_FAILED -> t("Carrier verification failed. Check the caller independently before sharing anything.",
            "नेटवर्क नंबर की पुष्टि नहीं कर सका। जानकारी देने से पहले खुद जाँचें।",
            "नेटवर्क पडताळणी अयशस्वी झाली. माहिती देण्याआधी स्वतंत्र तपासणी करा.",
            "Network verification fail hua. Kuch share karne se pehle caller ko verify karein.")
    }
}

internal class CallerCheck(val notice: CallerNotice?, val connection: Connection?)

internal fun PhoneService.lookupCaller(raw: String, failed: Boolean): CallerCheck {
    // Verification failure is a carrier signal even for national-format caller IDs.
    // Only an exact canonical match may select a rule or a gateway.
    val number = runCatching { incomingNumber(raw) }.getOrNull()
    if (number == null) {
        val ordinary = runCatching {
            raw.matches(Regex("""\+?[0-9]{7,15}""")) &&
                !getSystemService(TelephonyManager::class.java).isEmergencyNumber(raw)
        }.getOrDefault(false)
        return CallerCheck(notice(null, false, failed, !ordinary), null)
    }
    val rules = runCatching { ScreeningStore(this).update() }.getOrNull()
    val config = runCatching { Connection.load(this) }.getOrNull()
    return CallerCheck(notice(rules?.entries?.get(number), rules?.enabled == true, failed, false),
        config?.takeIf { !failed && it.number == number && rules?.entries?.get(number) != Rule.ALLOW })
}

/** No current line can authorize a provider action on another line. Direct calls stay manual. */
@Composable
internal fun LineProtection(phone: PhoneService, row: CallView, call: Call, single: Boolean,
                            revision: Int,
                            connect: (Connection, () -> Boolean) -> RoutedCall = { config, eligible ->
                                RoutedCall(phone.applicationContext, config, eligible = eligible)
                            },
                            onWarning: suspend () -> Unit) {
    val activity = LocalActivity.current ?: return
    val strings = LocalStrings.current
    if (single && row.state.canManage) {
        val alert by phone.simAlerts.current.collectAsState()
        alert?.takeIf { it.line == row.id }?.let {
            val message = it.risk?.message(strings)
            if (message != null) {
                Text(message, Modifier.semantics { liveRegion = LiveRegionMode.Assertive }, color = CsColors.Warn)
            } else {
                Text(strings.copyFor("App warnings on · No speech analysis", "ऐप चेतावनी चालू · बातचीत नहीं सुनी जाती",
                    "ॲप सूचना सुरू · संभाषण ऐकले जात नाही", "App alerts on · Speech check nahin hota"),
                    color = CsColors.TextSecondary)
            }
        }
    }
    val details = call.details
    if (details.callDirection != Call.Details.DIRECTION_INCOMING ||
        details.handlePresentation != TelecomManager.PRESENTATION_ALLOWED ||
        details.handle?.scheme != "tel" || details.handle?.fragment != null ||
        row.state.phase !in listOf(Phase.RINGING, Phase.ACTIVE) ||
        details.hasProperty(Call.Details.PROPERTY_CONFERENCE) || row.state.participant) return
    val raw = details.handle?.schemeSpecificPart ?: return
    val failed = details.callerNumberVerificationStatus == android.telecom.Connection.VERIFICATION_STATUS_FAILED
    val rulesVersion by ScreeningStore.revision.collectAsState()
    val check by key(call, raw, failed) {
        produceState<CallerCheck?>(null, revision, rulesVersion) {
            value = withContext(Dispatchers.IO) { phone.lookupCaller(raw, failed) }
        }
    }
    check?.notice?.let { kind ->
        Text(kind.message(strings), Modifier.semantics { liveRegion = LiveRegionMode.Assertive }, color = CsColors.Warn)
    }
    val config = check?.connection ?: return
    if (!single || !row.state.canManage || row.request != Request.NONE) return
    val routes by phone.routes.collectAsState()
    val muted by phone.muted.collectAsState()
    val selected = routes.singleOrNull { it.selected } ?: return
    if (muted || phone.issue.collectAsState().value) return
    val current = rememberUpdatedState(row)
    val session = remember(call, config.origin, config.number) {
        connect(config) {
            runCatching {
                val guard = phone.getSystemService(KeyguardManager::class.java)
                val alerts = phone.getSystemService(NotificationManager::class.java)
                val actual = phone.routes.value.singleOrNull { it.selected }
                val live = call.details
                activity.hasWindowFocus() && !guard.isDeviceLocked && !guard.isKeyguardLocked &&
                    phone.ownsPhone() && alerts.areNotificationsEnabled() &&
                    (alerts.getNotificationChannel(PhoneService.CHANNEL)?.importance ?: 0) > NotificationManager.IMPORTANCE_NONE && !phone.muted.value && !phone.issue.value &&
                    actual?.identifier == selected.identifier && actual?.name == selected.name &&
                    PhoneService.bound.value === phone && phone.calls.singleOrNull() === call &&
                    phone.book.current(current.value) === call && live.state == Call.STATE_ACTIVE &&
                    live.handle?.schemeSpecificPart == raw && live.callDirection == Call.Details.DIRECTION_INCOMING &&
                    live.handlePresentation == TelecomManager.PRESENTATION_ALLOWED &&
                    live.callerNumberVerificationStatus != android.telecom.Connection.VERIFICATION_STATUS_FAILED &&
                    call.children.isEmpty() && call.parent == null && !live.hasProperty(Call.Details.PROPERTY_CONFERENCE) &&
                    !live.hasProperty(Call.Details.PROPERTY_NETWORK_IDENTIFIED_EMERGENCY_CALL) &&
                    !live.hasProperty(Call.Details.PROPERTY_EMERGENCY_CALLBACK_MODE) &&
                    !phone.getSystemService(TelephonyManager::class.java).isEmergencyNumber(raw)
            }.getOrDefault(false)
        }
    }
    DisposableEffect(session) { onDispose { session.close() } }
    GatewayPanel(session, onWarning) { phone.book.tap(row, Control.END) }
}
