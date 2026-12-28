@file:Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
package com.example.scamcallmonitor.phone

import android.app.*
import android.content.*
import android.os.Build
import android.os.OutcomeReceiver
import android.telecom.*
import androidx.annotation.RequiresApi
import com.example.scamcallmonitor.R
import com.example.scamcallmonitor.ui.AppLanguageState
import com.example.scamcallmonitor.ui.settings.copyFor
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.UUID

internal data class Route(
    val name: String, val selected: Boolean, val identifier: android.os.ParcelUuid? = null, val request: () -> Unit
)

class PhoneService : InCallService() {
    internal companion object {
        val bound = MutableStateFlow<PhoneService?>(null)
        const val CHANNEL = "calls"
        const val NOTICE = 4601

        fun ensureChannel(manager: NotificationManager) {
            manager.createNotificationChannel(NotificationChannel(CHANNEL, "Phone calls",
                NotificationManager.IMPORTANCE_HIGH).apply {
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setSound(null, null) // Telecom owns the ringtone.
            })
        }
    }

    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    private val manager by lazy { getSystemService(NotificationManager::class.java) }
    internal val metadata = MutableStateFlow(0)
    internal val book = PhoneCalls(TelecomCalls(this, scope, { metadata.value++ }) {
        !it.details.hasProperty(Call.Details.PROPERTY_IS_EXTERNAL_CALL)
    }, scope)
    internal val routes = MutableStateFlow<List<Route>>(emptyList())
    internal val muted = MutableStateFlow(false)
    internal val issue = MutableStateFlow(false)
    internal val canAdd = MutableStateFlow(false)
    internal val requestedPad = MutableStateFlow<Long?>(null)
    internal val simAlerts = SimAlerts(this)
    private val buttons = mutableMapOf<String, Pair<CallView, Control>>()
    private var shown: CallView? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel(manager)
        bound.value = this
        simAlerts.observe(scope)
        scope.launch {
            book.calls.collect { rows ->
                val main = rows.firstOrNull { it.state.phase == Phase.RINGING }
                    ?: rows.firstOrNull { it.state.phase == Phase.SELECT_ACCOUNT }
                    ?: rows.firstOrNull { !it.state.participant && it.state.phase == Phase.ACTIVE }
                    ?: rows.firstOrNull { !it.state.participant }
                if (main !== shown) {
                    shown = main
                    buttons.clear()
                    if (main == null) manager.cancel(NOTICE) else show(main)
                }
            }
        }
    }

    private fun activity() = Intent(this, InCallActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        bound.value = this
        book.add(call)
        canAdd.value = canAddCall()
        if (call.details.state != Call.STATE_RINGING && book.calls.value.isNotEmpty()) onBringToForeground(false)
    }

    override fun onCallRemoved(call: Call) {
        book.remove(call)
        super.onCallRemoved(call)
    }

    override fun onBringToForeground(showDialpad: Boolean) {
        recover()
        if (showDialpad) requestedPad.value = book.calls.value.firstOrNull { it.permits(Control.TONE) }?.id
        if (ownsPhone() && book.calls.value.isNotEmpty()) runCatching { startActivity(activity()) }
    }

    override fun onCanAddCallChanged(canAddCall: Boolean) { canAdd.value = canAddCall }

    internal fun recover() {
        if (bound.value !== this) return
        if (!ownsPhone()) return clear()
        book.reconcile(calls.toList())
        canAdd.value = canAddCall()
    }

    internal fun addLine(row: CallView) {
        if (!row.state.canManage || !canAddCall() || book.current(row) == null ||
            book.calls.value.any { it.state.protectedCall }) return
        issue.value = runCatching {
            startActivity(Intent(this, DialActivity::class.java)
                .setAction(Intent.ACTION_DIAL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.isFailure
    }

    override fun onUnbind(intent: Intent): Boolean {
        clear()
        return super.onUnbind(intent)
    }

    private fun clear() {
        book.clear()
        simAlerts.clear()
        buttons.clear()
        requestedPad.value = null
        routes.value = emptyList()
        muted.value = false
        issue.value = false
        shown = null
        if (bound.value === this) {
            bound.value = null
            manager.cancel(NOTICE)
        }
    }

    override fun onDestroy() {
        clear()
        scope.cancel()
        super.onDestroy()
    }

    private fun button(row: CallView, action: Control): PendingIntent {
        val key = UUID.randomUUID().toString()
        buttons[key] = row to action
        return PendingIntent.getBroadcast(this, 0, Intent(this, CallButton::class.java).setAction(key),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT)
    }

    internal fun press(key: String) {
        val (row, control) = buttons.remove(key) ?: return
        if (book.tap(row, control) && control == Control.ANSWER) onBringToForeground(false)
    }

    /** Update the existing controls. A second notification can hide the warning in a group. */
    internal fun updateWarning(row: CallView, message: String?, channel: String) {
        if (shown !== row || bound.value !== this || book.calls.value.none { it === row }) return
        show(row, message, channel)
    }

    private fun show(row: CallView, warning: String? = null, warningChannel: String = CHANNEL) {
        val strings = AppLanguageState.strings(this)
        val s = PhoneStrings(strings)
        val incoming = row.state.phase == Phase.RINGING && row.permits(Control.ANSWER)
        val label = when (row.request) {
            Request.UNCONFIRMED -> s.failed
            Request.WAITING -> s.pending
            else -> s.phase(row.state.phase)
        }
        val person = Person.Builder().setName(label).setImportant(true).build()
        val open = PendingIntent.getActivity(this, 0, activity(), PendingIntent.FLAG_IMMUTABLE)
        val builder = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_monochrome).setContentIntent(open)
            .setCategory(Notification.CATEGORY_CALL).setOngoing(true)
            .setVisibility(Notification.VISIBILITY_PUBLIC).setContentTitle(label)
        val ringing = if (incoming) Notification.CallStyle.forIncomingCall(person,
            button(row, Control.DECLINE), button(row, Control.ANSWER)) else null
        if (ringing != null) {
            builder.setStyle(ringing)
            builder.setFullScreenIntent(open, true)
        } else if (row.permits(Control.END)) {
            // InCallService is system-bound. An ongoing CallStyle may require a foreground
            // service or a full-screen intent, neither of which belongs on an active line.
            builder.setContentText(s.backToCall).setOnlyAlertOnce(true)
                .addAction(Notification.Action.Builder(null, s.end, button(row, Control.END)).build())
        }
        if (warning != null) {
            // Keep the original answer/end buttons and generic text available on a locked phone.
            builder.setPublicVersion(builder.build().clone()).setVisibility(Notification.VISIBILITY_PRIVATE)
            if (ringing != null) {
                ringing.setVerificationText(warning)
                builder.setOnlyAlertOnce(true)
            } else {
                builder.setChannelId(warningChannel).setOnlyAlertOnce(false)
                    .setContentTitle(strings.copyFor("Possible scam · Pause and verify",
                        "संभावित धोखा · रुकें और जाँचें", "फसवणुकीची शक्यता · थांबा आणि तपासा", "Scam ho sakta hai · Ruk kar verify karein"))
                    .setContentText(warning).setStyle(Notification.BigTextStyle().bigText(warning))
            }
        }
        try {
            if (manager.areNotificationsEnabled() && manager.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE) {
                manager.notify(NOTICE, builder.build())
            } else onBringToForeground(false)
        } catch (_: RuntimeException) { onBringToForeground(false) }
    }

    internal fun audio(row: CallView, change: () -> Unit) {
        if (book.current(row)?.details?.state != Call.STATE_ACTIVE) return
        issue.value = runCatching(change).isFailure
    }

    override fun onCallAudioStateChanged(state: CallAudioState) {
        if (Build.VERSION.SDK_INT >= 34) return
        muted.value = state.isMuted
        val s = PhoneStrings(AppLanguageState.strings(this))
        routes.value = listOf(CallAudioState.ROUTE_EARPIECE to s.earpiece, CallAudioState.ROUTE_SPEAKER to s.speaker,
            CallAudioState.ROUTE_WIRED_HEADSET to s.wired, CallAudioState.ROUTE_BLUETOOTH to "Bluetooth")
            .filter { (type, _) -> state.supportedRouteMask and type != 0 }
            .map { (type, label) -> Route(label, state.route == type) { setAudioRoute(type) } }
    }

    @RequiresApi(34)
    override fun onMuteStateChanged(isMuted: Boolean) { muted.value = isMuted }

    @RequiresApi(34)
    override fun onAvailableCallEndpointsChanged(availableEndpoints: List<CallEndpoint>) {
        // An endpoint list may be published before the first active endpoint.
        val current: CallEndpoint? = currentCallEndpoint
        routes.value = availableEndpoints.map { endpoint ->
            Route(endpoint.endpointName.toString(), endpoint.identifier == current?.identifier, endpoint.identifier) {
                requestCallEndpointChange(endpoint, mainExecutor, object : OutcomeReceiver<Void, CallEndpointException> {
                    override fun onResult(result: Void?) = Unit
                    override fun onError(error: CallEndpointException) { issue.value = true }
                })
            }
        }
    }

    @RequiresApi(34)
    override fun onCallEndpointChanged(callEndpoint: CallEndpoint) {
        routes.value = routes.value.map { it.copy(selected = it.identifier == callEndpoint.identifier) }
    }
}

class CallButton : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        intent.action?.let { PhoneService.bound.value?.press(it) }
    }
}
