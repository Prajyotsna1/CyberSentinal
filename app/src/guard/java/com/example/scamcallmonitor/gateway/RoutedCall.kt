package com.example.scamcallmonitor.gateway

import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.mutableStateOf
import com.example.scamcallmonitor.detection.check.Level
import com.example.scamcallmonitor.pilot.*
import com.example.scamcallmonitor.screening.Rule
import com.example.scamcallmonitor.screening.ScreeningStore
import com.example.scamcallmonitor.screening.validRuleNumber
import kotlinx.coroutines.*
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicInteger

internal enum class LinkState { IDLE, CONNECTING, PAIRED, LIVE, STOPPED, UNAVAILABLE, MISSING_PACK, ENDED }

/** One owner, one incoming gateway leg, one explicit vote. No automatic reconnect. */
internal class RoutedCall(
    private val context: Context,
    private val config: Connection,
    private val transport: WebSocket.Factory = Connection.client,
    private val eligible: () -> Boolean
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val audio = TelephonyAudio()
    private val windows = SpeechWindows()
    private val policy = LiveEndPolicy()
    private var socket: WebSocket? = null
    private var closed = false
    private var autoMode: TrialMode? = null
    private var lastAudio = 0L
    private var start = 0L
    private var lastLocal = 0L
    private var lastRemote = 0L
    private val backlog = AtomicInteger()
    private val now = SystemClock::elapsedRealtime
    private val currentState = mutableStateOf(LinkState.IDLE)
    private val currentAlert = mutableStateOf<Warning?>(null)
    private val endState = mutableStateOf(EndView())
    private val activeMode = mutableStateOf<TrialMode?>(null)
    val state get() = currentState.value
    val warning get() = currentAlert.value
    val auto get() = endState.value
    val mode get() = activeMode.value
    private var checkedRules = false

    var loss: Loss? = null
        private set
    private val decoder = WindowDecoder()
    private val stream = PilotStream(scope, now, { loss = it; close(LinkState.UNAVAILABLE) },
        verifiedQuiet = { fresh() },
        onFinal = { speech, facts, captured ->
            if (withdrawal.containsMatchIn(speech.text)) {
                loss = Loss.WITHDRAWN
                close(LinkState.STOPPED)
            }
            else if (policy.monitoring) {
                policy.accept(speech, facts, captured, now())
                checkPolicy()
            }
        }) { alert, _, _ -> if (!closed) currentAlert.value = alert }

    internal val processedSpeech get() = stream.processedSpeech

    fun join(code: String) {
        if (state != LinkState.IDLE || !code.matches(Regex("[0-9]{6}")) || !eligible()) return
        currentState.value = LinkState.CONNECTING
        scope.launch {
            val installed = runCatching { runInterruptible(Dispatchers.IO) { decoder.prepare() } }.isSuccess
            if (!installed) return@launch close(LinkState.MISSING_PACK)
            if (!eligible()) return@launch close(LinkState.STOPPED)
            start = now()
            socket = transport.newWebSocket(config.socketRequest(), listener(code))
            while (isActive && !closed) {
                delay(150)
                // Provider completion can stop media before its HTTPS response reaches us.
                if (auto.stage == EndStage.SUBMITTED) continue
                if (!decoder.current) return@launch close(LinkState.MISSING_PACK)
                if (!eligible() || (state == LinkState.LIVE && now() - lastAudio > 1000) ||
                    (state != LinkState.LIVE && now() - start > 60000)) return@launch close(LinkState.UNAVAILABLE)
                stream.tick()
                checkPolicy()
            }
        }
    }

    private fun listener(code: String) = object : WebSocketListener() {
        override fun onOpen(webSocket: WebSocket, response: Response) {
            scope.launch {
                if (eligible() && !closed) webSocket.send(code) else close(LinkState.UNAVAILABLE)
            }
        }
        override fun onMessage(webSocket: WebSocket, text: String) {
            scope.launch { runCatching { control(text) }.onFailure { close(LinkState.UNAVAILABLE) } }
        }
        override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
            val at = now()
            if (bytes.size !in 13..805 || backlog.incrementAndGet() > 120) {
                webSocket.cancel()
                scope.launch { close(LinkState.UNAVAILABLE) }
                return
            }
            scope.launch {
                backlog.decrementAndGet()
                if (auto.stage == EndStage.SUBMITTED) return@launch
                val packet = bytes.toByteArray()
                try {
                    check(!closed && state == LinkState.LIVE && now() - at < 500)
                    audio.append(packet, at, ::receive)
                } catch (_: Exception) { close(LinkState.UNAVAILABLE) }
                finally { packet.fill(0) }
            }
        }
        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            scope.launch { close(LinkState.UNAVAILABLE) }
        }
        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            scope.launch { close(LinkState.UNAVAILABLE) }
        }
    }

    private fun control(text: String) {
        if (closed) return
        when (text) {
            "paired" -> {
                check(state == LinkState.CONNECTING)
                currentState.value = LinkState.PAIRED
            }
            "withdrawn" -> {
                loss = Loss.WITHDRAWN
                close(LinkState.STOPPED)
            }
            "ready" -> policy.acknowledge()
            "confirmed", "unconfirmed" -> {
                check(auto.stage == EndStage.SUBMITTED)
                policy.result(text == "confirmed")
                close(if (text == "confirmed") LinkState.ENDED else LinkState.UNAVAILABLE)
            }
            else -> {
                check(state == LinkState.PAIRED && text.length <= 160 && eligible())
                val data = JSONObject(text)
                val remote = requireNotNull(validRuleNumber(data.getString("remote")))
                autoMode = when (data.getString("mode")) {
                    "warn" -> null
                    "shadow" -> TrialMode.SHADOW
                    "disconnect" -> TrialMode.DISCONNECT
                    else -> error("Unknown mode")
                }
                lastAudio = now()
                currentState.value = LinkState.LIVE
                scope.launch {
                    val allowed = withContext(Dispatchers.IO) {
                        runCatching { ScreeningStore(context).update().entries[remote] != Rule.ALLOW }.getOrDefault(false)
                    }
                    checkedRules = allowed
                    if (!closed && allowed && audio.samples > 0) activeMode.value = autoMode
                }
            }
        }
    }

    private fun receive(first: Long, local: ShortArray, remote: ShortArray) {
        if (closed) { local.fill(0); remote.fill(0); return }
        lastAudio = now()
        if (checkedRules && activeMode.value == null) activeMode.value = autoMode
        val end = first + remote.size
        if (local.voiced()) lastLocal = end
        if (remote.voiced()) lastRemote = end
        if (policy.monitoring) checkPolicy()
        stream.offer(AudioPair(first, local, remote) { pcm ->
            val window = synchronized(windows) {
                // Prioritise complete utterances on a cold model or a slow processor.
                if (closed) null else windows.append(pcm, end, decoder::preview)
            } ?: return@AudioPair null
            try {
                val result = runInterruptible { decoder.decode(window.pcm, Spoken.EN) }
                synchronized(windows) { if (closed) null else windows.accept(window, result) }
            } finally { window.pcm.fill(0) }
        })
    }

    private fun fresh() = !closed && decoder.current && state == LinkState.LIVE && now() - lastAudio in 0..450L
    private fun ready(): Boolean {
        val first = policy.firstEvidence
        return fresh() && eligible() && mode != null && now() - start < 300000 &&
            (first == null || lastLocal <= first) && (!policy.view.counting || lastRemote <= policy.lastFinal)
    }
    private fun checkPolicy() {
        if (policy.monitoring || auto.stage in listOf(EndStage.GUIDE, EndStage.ENABLED))
            policy.check(now(), ready())
        endState.value = policy.view
    }
    fun next() {
        if (!ready() || warning != null || audio.samples == 0L) return
        when (auto.stage) {
            EndStage.OFF -> policy.guide()
            EndStage.GUIDE -> policy.enable()
            EndStage.ENABLED -> policy.arm(audio.samples)
            else -> return
        }
        endState.value = policy.view
    }
    fun keep() {
        if (closed || auto.stage == EndStage.SUBMITTED) return
        policy.cancel(keep = true)
        endState.value = policy.view
        socket?.send("keep")
        stream.dismiss()
    }
    fun frame(visible: Boolean) {
        val active = mode ?: return
        if (!auto.counting) return
        val before = auto.stage
        // Drain queued packets before the final vote. The 500 ms visibility deadline still applies.
        if (visible && before == EndStage.RECHECK && backlog.get() != 0) return
        policy.frame(now(), visible, ready() && !audio.pendingSpeech() && warning?.level == Level.DANGER, active)
        endState.value = policy.view
        if (before == auto.stage) return
        val command = when (auto.stage) {
            EndStage.COUNTING -> "count"
            EndStage.RECHECK -> "check"
            EndStage.SUBMITTED -> "end"
            EndStage.WOULD_END, EndStage.CANCELLED -> "keep"
            else -> return
        }
        if (socket?.send(command) != true) close(LinkState.UNAVAILABLE)
        if (command == "end") scope.launch {
            stream.close()
            decoder.close()
            audio.close()
            delay(9000)
            if (auto.stage == EndStage.SUBMITTED) close(LinkState.UNAVAILABLE)
        }
    }

    fun close(reason: LinkState = LinkState.STOPPED) {
        if (closed) return
        synchronized(windows) { closed = true; windows.reset() }
        policy.cancel()
        policy.result(false)
        endState.value = policy.view
        currentState.value = reason
        currentAlert.value = null
        stream.close()
        decoder.close()
        audio.close()
        socket?.send("stop")
        socket?.close(1000, null)
        socket = null
        scope.cancel()
    }

    private companion object {
        val withdrawal = Regex("""\b(stop|cancel|disable|end) (the )?(analysis|checking|recording|monitoring|scam check)\b|\bi withdraw (my )?consent\b""", RegexOption.IGNORE_CASE)
    }
}
