package com.example.scamcallmonitor.phone

import android.app.*
import android.app.usage.UsageEvents
import android.app.usage.UsageEventsQuery
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import android.telecom.Call
import android.telecom.PhoneAccount
import android.telecom.TelecomManager
import android.telephony.TelephonyManager
import androidx.annotation.RequiresApi
import com.example.scamcallmonitor.screening.ScreeningStore
import com.example.scamcallmonitor.ui.AppLanguageState
import com.example.scamcallmonitor.ui.settings.copyFor
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

internal const val WARNING_CHANNEL = "sim_warnings"

internal fun Context.hasUsageAccess(): Boolean = Build.VERSION.SDK_INT >= 35 && runCatching {
    getSystemService(AppOpsManager::class.java).checkOpNoThrow(
        AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), packageName
    ) == AppOpsManager.MODE_ALLOWED
}.getOrDefault(false)

internal fun Context.canWarn(): Boolean {
    val manager = getSystemService(NotificationManager::class.java)
    if (manager.getNotificationChannel(WARNING_CHANNEL) == null) {
        val name = AppLanguageState.strings(this).copyFor("SIM scam warnings", "सिम धोखाधड़ी चेतावनी",
            "सिम फसवणूक सूचना", "SIM scam alerts")
        manager.createNotificationChannel(NotificationChannel(WARNING_CHANNEL, name,
            NotificationManager.IMPORTANCE_HIGH).apply {
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            enableVibration(true)
        })
    }
    return manager.areNotificationsEnabled() &&
        (manager.getNotificationChannel(WARNING_CHANNEL)?.importance ?: 0) >= NotificationManager.IMPORTANCE_HIGH
}

/** Bound by Telecom, independent of the activity. This observer has no call control actions. */
internal class SimAlerts(
    private val phone: PhoneService,
    private val apps: Map<String, AppKind> = watchedApps
) {
    init { require(apps.isNotEmpty()) } // Empty filters would ask Android for every package.
    private var warned: CallView? = null
    private val banner = MutableStateFlow<AppWarning?>(null)
    val current = banner.asStateFlow()
    private var line: Long? = null
    private var caller: CallerNotice? = null
    private var risk = SimRisk()
    private var window: CallWindow? = null

    fun observe(scope: CoroutineScope) {
        scope.launch {
            combine(phone.book.calls, phone.metadata, ScreeningStore.revision) { rows, version, _ ->
                rows.singleOrNull() to version
            }.collectLatest { (row, version) ->
                try {
                    if (row == null || !row.canCheckSim()) clear() else watch(row, version)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: RuntimeException) {
                    // Losing a platform service must never break normal calling.
                    clear()
                }
            }
        }
    }

    fun clear() {
        warned?.let { runCatching { phone.updateWarning(it, null, PhoneService.CHANNEL) } }
        warned = null
        line = null
        caller = null
        risk = SimRisk()
        window = null
        banner.value = null
    }

    private suspend fun watch(row: CallView, version: Int) {
        val call = phone.book.current(row) ?: return clear()
        val details = call.details
        val raw = details.handle?.schemeSpecificPart
        if (details.handlePresentation != TelecomManager.PRESENTATION_ALLOWED ||
            details.handle?.scheme != "tel" || details.handle?.fragment != null ||
            raw == null || !raw.matches(Regex("""\+?[0-9]{7,15}""")) ||
            details.callDirection !in setOf(Call.Details.DIRECTION_INCOMING, Call.Details.DIRECTION_OUTGOING) ||
            details.hasProperty(Call.Details.PROPERTY_CONFERENCE) ||
            details.hasProperty(Call.Details.PROPERTY_GENERIC_CONFERENCE) ||
            details.hasProperty(Call.Details.PROPERTY_SELF_MANAGED) ||
            details.hasProperty(Call.Details.PROPERTY_IS_EXTERNAL_CALL) ||
            details.gatewayInfo != null || call.parent != null || call.children.isNotEmpty()) return clear()

        fun stillCurrent() = PhoneService.bound.value === phone && phone.metadata.value == version &&
            phone.book.calls.value.singleOrNull() === row && phone.calls.singleOrNull() === call &&
            call.details === details && phone.ownsPhone()

        if (!stillCurrent()) return clear()
        if (line != row.id) {
            clear()
            line = row.id
        }
        if (row.state.canManage && window == null) {
            window = CallWindow(System.currentTimeMillis(), SystemClock.elapsedRealtime())
        }
        val eligible = withContext(Dispatchers.IO) {
            val account = details.accountHandle?.let { phone.getSystemService(TelecomManager::class.java).getPhoneAccount(it) }
            account?.hasCapabilities(PhoneAccount.CAPABILITY_SIM_SUBSCRIPTION) == true &&
                !phone.getSystemService(TelephonyManager::class.java).isEmergencyNumber(raw) && phone.canWarn()
        }
        if (!eligible || !stillCurrent()) return clear()

        if (details.callDirection == Call.Details.DIRECTION_INCOMING) {
            val failed = details.callerNumberVerificationStatus == android.telecom.Connection.VERIFICATION_STATUS_FAILED
            val result = withContext(Dispatchers.IO) { phone.lookupCaller(raw, failed) }
            if (!stillCurrent() || result.connection != null) return clear()
            if (risk.latest == null && (caller != result.notice || warned !== row && result.notice != null)) {
                warn(row, result.notice?.message(AppLanguageState.strings(phone)))
            }
            caller = result.notice
        }
        val active = window ?: return
        if (!row.state.canManage || Build.VERSION.SDK_INT < 35 || !phone.hasUsageAccess()) {
            if (banner.value != null) clear()
            return
        }
        while (stillCurrent()) {
            val opened = withContext(Dispatchers.IO) { readApps(active) } ?: return clear()
            if (!stillCurrent() || !phone.hasUsageAccess()) return clear()
            val warning = risk.observe(opened)
            banner.value = AppWarning(row.id, risk.latest)
            if (warning != null || warned !== row && risk.latest != null) {
                warn(row, risk.latest?.message(AppLanguageState.strings(phone)))
            }
            delay(1000)
        }
        clear()
    }

    @RequiresApi(35)
    private fun readApps(active: CallWindow): Set<AppKind>? {
        if (!phone.hasUsageAccess() || !phone.canWarn()) return null
        if (!phone.getSystemService(PowerManager::class.java).isInteractive ||
            phone.getSystemService(KeyguardManager::class.java).isDeviceLocked) return emptySet()
        val now = System.currentTimeMillis()
        val start = active.since(now, SystemClock.elapsedRealtime()) ?: return null
        if (start >= now) return emptySet()
        val query = UsageEventsQuery.Builder(start, now)
            .setEventTypes(UsageEvents.Event.ACTIVITY_RESUMED)
            .setPackageNames(*apps.keys.toTypedArray()).build()
        val events = phone.getSystemService(UsageStatsManager::class.java).queryEvents(query) ?: return null
        val event = UsageEvents.Event()
        return buildSet {
            while (events.getNextEvent(event)) {
                if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED && event.timeStamp in start until now) {
                    apps[event.packageName]?.let { add(it) }
                }
            }
        }
    }

    private fun warn(row: CallView, message: String?) {
        if (!phone.canWarn()) return
        phone.updateWarning(row, message, WARNING_CHANNEL)
        warned = if (message == null) null else row
    }
}
