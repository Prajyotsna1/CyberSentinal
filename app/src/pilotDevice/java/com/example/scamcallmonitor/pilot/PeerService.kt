package com.example.scamcallmonitor.pilot

import android.Manifest
import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.*
import android.telecom.DisconnectCause
import androidx.core.telecom.*
import com.example.scamcallmonitor.R
import com.example.scamcallmonitor.ScamCallApplication
import com.example.scamcallmonitor.media.SpeechModel
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.UUID

internal enum class Link { IDLE, CONNECTING, TALKING, HELD, ENDING, ENDED, FAILED }
internal data class PeerView(
    val link: Link = Link.IDLE,
    val host: Boolean = false,
    val route: CallEndpointCompat? = null,
    val endpoints: List<CallEndpointCompat> = emptyList(),
    val muted: Boolean = false,
    val localLanguage: Spoken? = null,
    val peerLanguage: Spoken? = null,
    val checkingPack: Boolean = false,
    val vibrate: Boolean = false,
    val receivingAudio: Boolean = false,
    val heardOther: Boolean = false,
    val heardMe: Boolean = false,
    val repeatPhrase: Boolean = false,
    val calibrated: Boolean = false,
    val stopped: Loss? = null,
    val warning: Warning? = null,
    val warnings: Int = 0
) {
    val localConsent get() = localLanguage != null
    val peerConsent get() = peerLanguage != null
    val knownRoute get() = when (route?.type) {
        CallEndpointCompat.TYPE_EARPIECE, CallEndpointCompat.TYPE_SPEAKER,
        CallEndpointCompat.TYPE_WIRED_HEADSET, CallEndpointCompat.TYPE_BLUETOOTH -> true
        else -> false
    }
}

internal const val FIRST_PHRASE = "This is a simple test message."
internal const val SECOND_PHRASE = "Please check the weather today."

class PeerService : Service() {
    internal companion object {
        private const val CHANNEL = "pilot-call"
        private const val ID = 4602
        private var pending: Invitation? = null
        var current: PeerService? = null
            private set
        val view = MutableStateFlow(PeerView())

        fun permitted(context: Context) = context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED && context.getSystemService(NotificationManager::class.java)
            .areNotificationsEnabled()

        fun join(context: Context, invitation: Invitation) {
            if (current != null || pending != null || !permitted(context)) return
            pending = invitation
            view.value = PeerView(Link.CONNECTING, invitation.host)
            try {
                context.startForegroundService(Intent(context, PeerService::class.java))
            } catch (_: RuntimeException) {
                pending = null
                view.value = PeerView(Link.FAILED)
            }
        }

        fun cancelJoin() {
            if (view.value.link != Link.CONNECTING) return
            current?.let { it.end(); return }
            pending = null
            view.value = PeerView(Link.ENDED)
        }
    }

    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    private val manager by lazy { getSystemService(NotificationManager::class.java) }
    private val hangup = UUID.randomUUID().toString()
    private var control: CallControlScope? = null
    private var voice: VoicePeer? = null
    private var audio: CallAudio? = null
    internal val processedSpeech get() = audio?.processedSpeech == true
    internal val lastVoiceMs get() = audio?.lastVoiceMs ?: 0L
    private var pendingStop: Signal? = null
    private var lastAlive = 0L
    private var localMute = false
    private var systemMute = false
    private var ending = false
    private var calibrating = 0L
    private var state: PeerView
        get() = view.value
        set(value) { if (current === this) view.value = value }

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action != null) {
            if (intent.action == hangup) end()
            if (current == null && pending == null) stopSelf()
            return START_NOT_STICKY
        }
        val invitation = pending ?: run {
            if (current == null) stopSelf(startId)
            return START_NOT_STICKY
        }
        pending = null
        current = this
        try {
            val title = getString(R.string.app_name)
            manager.createNotificationChannel(NotificationChannel(CHANNEL, title, NotificationManager.IMPORTANCE_LOW))
            check(permitted(this) && manager.getNotificationChannel(CHANNEL).importance != NotificationManager.IMPORTANCE_NONE)
            val open = PendingIntent.getActivity(this, 0, Intent(this, PeerActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE)
            val finish = PendingIntent.getService(this, 0, Intent(this, PeerService::class.java).setAction(hangup),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT)
            val notice = Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_launcher_monochrome)
                .setContentIntent(open).setOngoing(true).setCategory(Notification.CATEGORY_CALL)
                .setStyle(Notification.CallStyle.forOngoingCall(Person.Builder().setName(title).build(), finish)).build()
            startForeground(ID, notice, ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL or
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            scope.launch { register(invitation) }
        } catch (_: Exception) { end(failure = true) }
        return START_NOT_STICKY
    }

    private external fun protectDiagnostics()

    private suspend fun register(invitation: Invitation) {
        try {
            System.loadLibrary("cs_media")
            protectDiagnostics()
            val calls = CallsManager(this)
            calls.registerAppWithTelecom(CallsManager.CAPABILITY_BASELINE)
            // Both participants explicitly join a private room. Never submit a telephone URI.
            val attributes = CallAttributesCompat(getString(R.string.app_name),
                Uri.fromParts("sip", "pair@pilot.invalid", null), CallAttributesCompat.DIRECTION_OUTGOING,
                CallAttributesCompat.CALL_TYPE_AUDIO_CALL, CallAttributesCompat.SUPPORTS_SET_INACTIVE,
                isLogExcluded = true)
            calls.addCall(attributes,
                onAnswer = { error("No incoming dial-out") },
                onDisconnect = { withContext(Dispatchers.Main.immediate) { end(platform = true) } },
                onSetActive = { withContext(Dispatchers.Main.immediate) { resumeMedia() } },
                onSetInactive = { withContext(Dispatchers.Main.immediate) { pauseMedia() } }
            ) {
                val telecom = this
                scope.launch {
                    if (ending) {
                        telecom.disconnect(DisconnectCause(DisconnectCause.LOCAL))
                        return@launch
                    }
                    control = telecom
                    observe(telecom)
                    try {
                        val rtc = VoicePeer(applicationContext, ::activate, ::receive, { end(failure = true) })
                        voice = rtc
                        withTimeout(90_000) {
                            invitation.exchange(applicationContext, rtc)
                            rtc.waitForPeer()
                        }
                    } catch (_: Exception) { end(failure = true) }
                }
            }
            if (!ending) end(failure = true, platform = true)
        } catch (_: Exception) { end(failure = true, platform = true) }
    }

    private fun observe(telecom: CallControlScope) {
        scope.launch { telecom.currentCallEndpoint.collect(::endpointChanged) }
        scope.launch { telecom.availableEndpoints.collect { state = state.copy(endpoints = it) } }
        scope.launch { telecom.isMuted.collect { systemMute = it; applyMute() } }
    }

    internal fun endpointChanged(endpoint: CallEndpointCompat) {
        if (ending) return
        val old = state.route
        if (old != null && (old.identifier != endpoint.identifier || old.type != endpoint.type))
            stopAnalysis(Loss.ROUTE)
        state = state.copy(route = endpoint)
        if (!state.knownRoute && state.link == Link.TALKING) stopAnalysis(Loss.ROUTE)
    }

    private fun activate() {
        scope.launch {
            try {
                if (ending) return@launch
                check(control?.setActive() is CallControlResult.Success)
                if (ending) return@launch
                state = state.copy(link = Link.TALKING)
                if (state.route != null && !state.knownRoute) stopAnalysis(Loss.ROUTE)
                applyMute()
                lastAlive = SystemClock.elapsedRealtime()
                while (isActive && !ending) {
                    val now = SystemClock.elapsedRealtime()
                    if (now - lastAlive > 3_000) {
                        end(failure = true)
                        return@launch
                    }
                    // A withdrawal takes precedence over the heartbeat on the ordered
                    // channel. A transient send failure must never directly hang up.
                    val next = pendingStop ?: Signal.ALIVE
                    if (voice?.send(next) == true) pendingStop = null
                    else stopAnalysis(Loss.GAP)
                    if (now - lastAlive > 1_500) stopAnalysis(Loss.GAP)
                    if (!alertsAvailable() || (audio != null && !eligible())) {
                        stopAnalysis(Loss.ALERTS)
                    }
                    if (audio != null && !state.calibrated && now - calibrating > 25_000) stopAnalysis(Loss.ONE_SIDE)
                    audio?.tick()
                    delay(500)
                }
            } catch (_: Exception) { end(failure = true) }
        }
    }

    internal fun pauseMedia() {
        if (ending) return
        stopAnalysis(Loss.INELIGIBLE)
        voice?.active(false, true)
        state = state.copy(link = Link.HELD)
    }

    internal fun resumeMedia() {
        if (state.link != Link.HELD || ending) return
        state = state.copy(link = Link.TALKING)
        applyMute()
    }

    fun select(endpoint: CallEndpointCompat) {
        if (endpoint !in state.endpoints || ending || endpoint.identifier == state.route?.identifier) return
        stopAnalysis(Loss.ROUTE)
        scope.launch { runCatching { control?.requestEndpointChange(endpoint) } }
    }

    fun mute() { localMute = !localMute; applyMute() }

    fun vibration(enabled: Boolean) {
        if (!ending && state.stopped == null) state = state.copy(vibrate = enabled)
    }

    private fun applyMute() {
        state = state.copy(muted = systemMute || localMute)
        if (state.muted) stopAnalysis(Loss.ONE_SIDE)
        voice?.active(state.link == Link.TALKING, state.muted)
    }

    private fun receive(message: Signal) {
        if (ending) return
        when (message) {
            Signal.ALIVE -> lastAlive = SystemClock.elapsedRealtime()
            Signal.END -> end()
            Signal.DECLINE -> stopAnalysis(Loss.DECLINED, send = false)
            Signal.MISMATCH -> stopAnalysis(Loss.LANGUAGE, send = false)
            Signal.STOP -> stopAnalysis(Loss.WITHDRAWN, send = false)
            Signal.ENGLISH, Signal.HINDI, Signal.MARATHI, Signal.HINGLISH -> if (state.stopped == null) {
                if (state.peerConsent) return stopAnalysis(Loss.INELIGIBLE)
                state = state.copy(peerLanguage = message.language)
                startAnalysis()
            }
            Signal.REPEAT -> if (audio != null && !state.heardMe && (state.host || state.heardOther)) {
                state = state.copy(repeatPhrase = true)
            }
            Signal.VERIFIED -> if (audio != null) {
                state = state.copy(heardMe = true, repeatPhrase = false)
                checkPhrases()
            }
        }
    }

    private fun alertsAvailable() = permitted(this) &&
        (manager.getNotificationChannel(CHANNEL)?.importance ?: 0) > NotificationManager.IMPORTANCE_NONE

    private fun eligible() = !ending && state.link == Link.TALKING && state.stopped == null &&
        state.knownRoute && !state.muted && alertsAvailable() && PeerActivity.visible &&
        !getSystemService(KeyguardManager::class.java).isDeviceLocked

    internal fun agree(language: Spoken = Spoken.EN) {
        if (!eligible() || state.localConsent || state.checkingPack) return
        state = state.copy(checkingPack = true)
        scope.launch {
            val ready = withContext(Dispatchers.IO) {
                runCatching {
                    val packs = ScamCallApplication.instance.speech
                    packs.current() == SpeechModel.Tiny &&
                        (language == Spoken.EN || packs.current(language.model) == language.model)
                }.getOrDefault(false)
            }
            if (ending || state.stopped != null) return@launch
            state = state.copy(checkingPack = false)
            if (!ready) return@launch stopAnalysis(Loss.MODEL)
            if (!eligible()) return@launch stopAnalysis(Loss.INELIGIBLE)
            state = state.copy(localLanguage = language)
            if (voice?.send(Signal.entries.single { it.language == language }) != true) return@launch stopAnalysis(Loss.GAP)
            startAnalysis()
        }
    }

    private fun startAnalysis() {
        if (!state.localConsent || !state.peerConsent || audio != null) return
        if (state.localLanguage != state.peerLanguage) return stopAnalysis(Loss.LANGUAGE)
        if (!eligible()) return stopAnalysis(Loss.INELIGIBLE)
        calibrating = SystemClock.elapsedRealtime()
        audio = CallAudio(scope, state.host, { state = state.copy(receivingAudio = true) }, {
            if (!state.heardOther) {
                state = state.copy(heardOther = true)
                if (voice?.send(Signal.VERIFIED) == true) checkPhrases() else stopAnalysis(Loss.GAP)
            }
        }, { stopAnalysis(it) }, requireNotNull(state.localLanguage), retry = {
            if ((!state.host || state.heardMe) && !state.heardOther && voice?.send(Signal.REPEAT) != true) {
                stopAnalysis(Loss.GAP)
            }
        }) { warning, count, _ ->
            if (!eligible()) stopAnalysis(Loss.ALERTS)
            else if (state.calibrated) state = state.copy(warning = warning, warnings = count)
        }
        voice?.analysis = audio
    }

    private fun checkPhrases() {
        if (state.heardOther && state.heardMe && eligible() && audio != null) {
            audio?.verify()
            state = state.copy(calibrated = true)
        }
    }

    fun keep() { audio?.dismiss() }

    internal fun stopAnalysis(reason: Loss, send: Boolean = true) {
        if (state.stopped != null || ending) return
        voice?.analysis = null
        audio?.close()
        audio = null
        state = state.copy(stopped = reason, localLanguage = null, peerLanguage = null, checkingPack = false,
            receivingAudio = false, calibrated = false, warning = null, warnings = 0, vibrate = false,
            heardMe = false, heardOther = false, repeatPhrase = false)
        val signal = when (reason) {
            Loss.DECLINED -> Signal.DECLINE
            Loss.LANGUAGE -> Signal.MISMATCH
            else -> Signal.STOP
        }
        if (send && voice?.send(signal) != true) pendingStop = signal
    }

    fun end(failure: Boolean = false, platform: Boolean = false) {
        if (ending) return
        ending = true
        state = PeerView(Link.ENDING)
        release()
        scope.launch {
            val result = if (platform || control == null) true else runCatching {
                withTimeout(4_000) {
                    control?.disconnect(DisconnectCause(DisconnectCause.LOCAL)) is CallControlResult.Success
                }
            }.getOrDefault(false)
            state = PeerView(if (failure || !result) Link.FAILED else Link.ENDED)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun release() {
        voice?.analysis = null
        audio?.close()
        audio = null
        voice?.send(Signal.END)
        voice?.close()
        voice = null
    }

    override fun onDestroy() {
        ending = true
        release()
        scope.cancel()
        if (current === this) {
            if (state.link != Link.ENDED) state = PeerView(Link.FAILED)
            current = null
        }
        super.onDestroy()
    }
}
