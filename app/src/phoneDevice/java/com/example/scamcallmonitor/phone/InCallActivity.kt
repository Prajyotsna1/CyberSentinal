@file:Suppress("DEPRECATION")
package com.example.scamcallmonitor.phone

import com.example.scamcallmonitor.protectPrivateWindow
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.telecom.Call
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.core.content.ContextCompat
import com.example.scamcallmonitor.detection.check.*
import com.example.scamcallmonitor.ui.*
import com.example.scamcallmonitor.ui.help.*
import com.example.scamcallmonitor.ui.settings.copyFor

class InCallActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        protectPrivateWindow()
        AppLanguageState.init(this)
        setContent {
            SaffronTheme {
                val service by PhoneService.bound.collectAsState()
                val current = service
                if (current == null) LaunchedEffect(Unit) { finish() }
                else Box(Modifier.fillMaxSize().sentinelBackdrop()) { key(current) { Controls(current) } }
            }
        }
    }

    @Composable private fun Controls(phone: PhoneService) {
        val rows by phone.book.calls.collectAsState()
        val strings = LocalStrings.current
        val s = PhoneStrings(strings)
        var help by remember { mutableStateOf<String?>(null) }
        val keyguard = getSystemService(KeyguardManager::class.java)
        fun privateScreen() = keyguard.isDeviceLocked || keyguard.isKeyguardLocked
        var locked by remember { mutableStateOf(privateScreen()) }
        LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
            locked = privateScreen()
            phone.recover()
        }
        LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { locked = true; help = null }
        DisposableEffect(phone) {
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    locked = intent.action == Intent.ACTION_SCREEN_OFF || privateScreen()
                    if (locked) help = null
                }
            }
            val filter = IntentFilter(Intent.ACTION_SCREEN_OFF).apply { addAction(Intent.ACTION_USER_PRESENT) }
            ContextCompat.registerReceiver(this@InCallActivity, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            onDispose { unregisterReceiver(receiver) }
        }
        LaunchedEffect(rows.isEmpty()) { if (rows.isEmpty()) finish() }
        val scroll = rememberScrollState()
        val incoming = rows.firstOrNull { it.state.phase == Phase.RINGING || it.state.phase == Phase.SELECT_ACCOUNT }
        LaunchedEffect(incoming?.id) {
            if (incoming != null) {
                help = null
                scroll.scrollTo(0)
            }
        }
        Column(Modifier.safeDrawingPadding().verticalScroll(scroll).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val revision by phone.metadata.collectAsState()
            rows.sortedBy { when {
                it === incoming -> 0
                it.state.participant -> 3
                it.state.phase == Phase.ACTIVE -> 1
                else -> 2
            } }.forEach { row ->
                key(row.id) { Line(phone, row, s, rows, locked, revision) { scroll.scrollTo(0) } }
            }
            if (phone.issue.collectAsState().value) Text(s.unavailable, color = CsColors.Warn)
            if (!locked) {
                Text(strings.callHelp.note)
                OutlinedButton(onClick = { help = java.util.UUID.randomUUID().toString() }) { Text(strings.callHelp.title) }
            }
        }
        val session = help
        if (session != null && !locked) HelpNow(onClose = { help = null }, duringCall = true,
            open = {
                ActionPolicy.allows(Effect.OPEN_HELP_DESTINATION, Source.MANUAL, session, help,
                    userGesture = true, consent = !privateScreen()) && it.open(this)
            })
    }

    @Composable private fun Line(
        phone: PhoneService, row: CallView, s: PhoneStrings, all: List<CallView>, locked: Boolean, revision: Int, onWarning: suspend () -> Unit
    ) {
        val strings = LocalStrings.current
        val book = phone.book
        val call = remember(row, revision) { book.current(row) }
        val label = when {
            row.state.emergency -> s.emergency
            row.state.callback -> s.callback
            row.state.participant -> s.participant
            call?.details?.hasProperty(Call.Details.PROPERTY_CONFERENCE) == true -> s.conference
            else -> strings.speakerCaller
        }
        val number = if (!locked && call?.details?.handlePresentation == TelecomManager.PRESENTATION_ALLOWED)
            call.details.handle?.schemeSpecificPart?.takeIf(::dialable) else null
        val line = "$label ${row.id}"
        Box(Modifier.glassPanel(CsColors.CatOtpDuringCall).semantics { isTraversalGroup = true }) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("$line · " + s.phase(row.state.phase), Modifier.semantics {
                    heading()
                    liveRegion = LiveRegionMode.Polite
                }, style = MaterialTheme.typography.titleLarge)
                if (number != null) Text(number, style = MaterialTheme.typography.headlineMedium)
                if (!locked && call != null && !row.state.protectedCall) {
                    LineProtection(phone, row, call, all.size == 1, revision, onWarning = onWarning)
                }
                when (row.request) {
                    Request.WAITING -> Text(s.pending)
                    Request.UNCONFIRMED -> Text(s.failed, color = CsColors.Warn)
                    Request.FAILED -> Text(s.unavailable, color = CsColors.Warn)
                    else -> Unit
                }
                if (call != null && row.state.phase == Phase.SELECT_ACCOUNT) {
                    val options = accounts(call)
                    options.forEachIndexed { i, option ->
                        val name = runCatching { getSystemService(TelecomManager::class.java).getPhoneAccount(option)?.label }
                            .getOrNull()?.takeUnless { locked } ?: "SIM ${i + 1}"
                        Button(onClick = {
                            val active = book.current(row) ?: return@Button
                            phone.issue.value = runCatching {
                                check(option in accounts(active))
                                active.phoneAccountSelected(option, false)
                            }.isFailure
                        }) { Text(name.toString()) }
                    }
                    if (options.isEmpty()) Text(s.unavailable)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((action, title) in listOf(Control.ANSWER to s.answer, Control.DECLINE to s.decline,
                        Control.END to s.end, Control.HOLD to s.hold, Control.RESUME to s.resume)) {
                        if (row.permits(action)) {
                            val end = action == Control.END || action == Control.DECLINE
                            Button(onClick = { book.tap(row, action) }, modifier = Modifier.semantics {
                                contentDescription = "$title · $line"
                            },
                                colors = if (end) ButtonDefaults.buttonColors(CsColors.DangerStrong, CsColors.OnDanger)
                                    else ButtonDefaults.buttonColors()) { Text(title) }
                        }
                    }
                }
                if (!locked && call != null && all.size == 1 && row.state.canManage &&
                    row.request == Request.NONE && !call.details.hasProperty(Call.Details.PROPERTY_CONFERENCE)) {
                    key(call) { InCallCheck() }
                }
                if (!locked && row.state.participant && row.state.canSeparate && !row.state.protectedCall &&
                    row.request == Request.NONE) {
                    OutlinedButton(onClick = {
                        val current = book.current(row) ?: return@OutlinedButton
                        phone.issue.value = runCatching { current.splitFromConference() }.isFailure
                    }) { Text(s.split + " · " + row.id) }
                }
                if (row.permits(Control.TONE)) {
                    val muted by phone.muted.collectAsState()
                    val routes by phone.routes.collectAsState()
                    var pad by remember { mutableStateOf(false) }
                    val requested by phone.requestedPad.collectAsState()
                    LaunchedEffect(requested) {
                        if (requested == row.id) {
                            pad = true
                            phone.requestedPad.value = null
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(muted, { phone.audio(row) { phone.setMuted(!muted) } }, { Text(s.mute) })
                        FilterChip(pad, { pad = !pad }, { Text(s.dialPad) })
                        if (!locked) routes.forEach { route ->
                            FilterChip(route.selected, {
                                if (phone.routes.value.any { it === route }) phone.audio(row, route.request)
                            }, { Text(route.name) })
                        }
                    }
                    if (pad) Pad(true) { book.tap(row, Control.TONE, it) }
                    if (!locked && call != null && row.state.canManage && all.none { it.state.protectedCall }) {
                        if (phone.canAdd.collectAsState().value) {
                            OutlinedButton(onClick = { phone.addLine(row) }) { Text(s.add) }
                        }
                        for (other in all.filter { it !== row && it.state.phase == Phase.HELD && !it.state.participant }) {
                            val target = remember(other, revision) { book.current(other) }
                            if (call.conferenceableCalls.any { it === target }) {
                                OutlinedButton(onClick = {
                                    phone.audio(row) {
                                        val second = book.current(other) ?: return@audio
                                        if (call.conferenceableCalls.any { it === second }) call.conference(second)
                                    }
                                }) { Text(s.conference + " · " + other.id) }
                            }
                        }
                        if (row.state.canMerge) {
                            OutlinedButton(onClick = { phone.audio(row) { call.mergeConference() } }) { Text(s.conference) }
                        }
                        if (row.state.canSwap) {
                            OutlinedButton(onClick = { phone.audio(row) { call.swapConference() } }) { Text(s.swap) }
                        }
                    }
                }
            }
        }
    }

    private fun accounts(call: Call): List<PhoneAccountHandle> {
        val offered = call.details.extras?.getParcelableArrayList<PhoneAccountHandle>(Call.AVAILABLE_PHONE_ACCOUNTS)
            ?: call.details.intentExtras?.getParcelableArrayList<PhoneAccountHandle>(Call.AVAILABLE_PHONE_ACCOUNTS)
        return offered ?: try {
            getSystemService(TelecomManager::class.java).callCapablePhoneAccounts
        } catch (_: SecurityException) { emptyList() }
    }
}
