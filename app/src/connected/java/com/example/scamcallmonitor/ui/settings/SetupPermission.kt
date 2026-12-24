package com.example.scamcallmonitor.ui.settings

import android.app.role.RoleManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PhoneInTalk
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.scamcallmonitor.screening.*
import com.example.scamcallmonitor.state.TestMonitor
import com.example.scamcallmonitor.ui.CsColors
import com.example.scamcallmonitor.ui.LocalStrings
import com.example.scamcallmonitor.ui.help.help
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Check for role withdrawal even when the user returns to Home or Tips. */
internal fun androidx.activity.ComponentActivity.refreshCallAccess() {
    val app = applicationContext
    if (app.screeningAccess() == Access.HELD) return
    lifecycleScope.launch(Dispatchers.IO) {
        // Remember the loss even if the role changes again while the file is being opened.
        runCatching { ScreeningStore(app).update { it.off() } }
    }
}

@Composable
internal fun SettingsScreen(monitor: TestMonitor, testControls: @Composable () -> Unit = {}) {
    val protection: (@Composable () -> Unit)? = if (monitor.setupAvailable) null else ({ ScreeningSettings() })
    MonitoringSettings(monitor.status.collectAsState().value, monitor::setConsent, false,
        setupAvailable = monitor.setupAvailable, testControls = testControls, protection = protection) {}
}

@Composable
internal fun ScreeningSettings() {
    val context = LocalContext.current
    val store = remember(context) { ScreeningStore(context.applicationContext) }
    val scope = rememberCoroutineScope()
    var rules by remember { mutableStateOf<Rules?>(null) }
    var access by remember { mutableStateOf(Access.UNAVAILABLE) }
    var busy by remember { mutableStateOf(false) }
    var denied by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var confirming by remember { mutableStateOf(false) }

    fun update(change: (Rules) -> Rules = { it }) {
        if (busy) return
        busy = true
        scope.launch {
            rules = withContext(Dispatchers.IO) { runCatching { store.update(change) }.getOrNull() }
            access = context.screeningAccess()
            failed = rules == null
            busy = false
        }
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        // The result code alone grants nothing. A fresh tap is required to enable screening.
        denied = context.screeningAccess() != Access.HELD
        update()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { update() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        editing = false
        confirming = false
    }
    val strings = LocalStrings.current
    val s = remember(strings) { ScreeningStrings(strings) }
    val current = rules
    val active = access == Access.HELD && current?.enabled == true
    val automatic = active && current.automatic

    Card(shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, CsColors.Outline),
        colors = CardDefaults.cardColors(containerColor = CsColors.Surface)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Outlined.PhoneInTalk, null, tint = CsColors.Accent)
                Text(s.title, Modifier.semantics { heading() }, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (failed) {
                Text(s.failed, color = CsColors.Warn)
                OutlinedButton(onClick = { update() }, enabled = !busy) { Text(s.retry) }
            } else if (current != null) {
                val status = when {
                    access == Access.UNAVAILABLE -> s.unavailable
                    active -> s.active
                    else -> strings.help.off
                }
                Text(s.incoming + " · " + status, Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    fontWeight = FontWeight.SemiBold, color = CsColors.Accent)
                Text(s.disclosure, color = CsColors.TextSecondary)
                if (access != Access.UNAVAILABLE) {
                    Text(s.replace, color = CsColors.TextSecondary)
                    if (denied && access == Access.MISSING) Text(s.denied, color = CsColors.Warn)
                    Button(modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), enabled = !busy, onClick = {
                        if (access == Access.MISSING) {
                            try {
                                val roles = checkNotNull(context.getSystemService(RoleManager::class.java))
                                launcher.launch(roles.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING))
                            } catch (_: RuntimeException) {
                                denied = true
                                update()
                            }
                        } else update { if (active) it.off() else it.copy(enabled = true, automatic = false) }
                    }) {
                        Text(when {
                            access == Access.MISSING -> s.choose
                            active -> s.stop
                            else -> s.enable
                        })
                    }
                }
                OutlinedButton(modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    enabled = !busy, onClick = { editing = true }) {
                    Text(s.rules + " (" + current.entries.size + ")")
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(s.automatic, Modifier.weight(1f))
                    Switch(checked = automatic, enabled = active && !busy,
                        modifier = Modifier.semantics { contentDescription = s.automatic },
                        onCheckedChange = { turnOn ->
                            if (turnOn) confirming = true else update { it.copy(automatic = false) }
                        })
                }
                if (!automatic) Text(s.allPass, color = CsColors.TextSecondary)
            }
            HorizontalDivider()
            listOf(s.controls, s.audio, s.hangup).forEach { label ->
                Text(label + " · " + s.unavailable, fontWeight = FontWeight.SemiBold)
            }
            Text(s.boundary, color = CsColors.TextSecondary)
        }
    }
    if (confirming && active) {
        AlertDialog(onDismissRequest = { confirming = false }, title = { Text(s.automatic) },
            text = { Text(s.confirm) },
            dismissButton = { TextButton(onClick = { confirming = false }) { Text(strings.cancel) } },
            confirmButton = {
                Button(enabled = !busy, onClick = {
                    confirming = false
                    update { it.copy(automatic = it.enabled) }
                }) { Text(s.automatic) }
            })
    }
    if (editing && current != null) {
        NumberRules(current, s, busy, { editing = false }) { change -> update(change) }
    }
}

@Composable
internal fun NumberRules(
    rules: Rules, s: ScreeningStrings, busy: Boolean,
    close: () -> Unit, update: ((Rules) -> Rules) -> Unit
) {
    val strings = LocalStrings.current
    var original by remember { mutableStateOf<String?>(null) }
    var input by remember { mutableStateOf("") }
    var choice by remember { mutableStateOf(Rule.ALLOW) }
    var adding by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf(false) }

    fun start(number: String? = null, remove: Boolean = false) {
        original = number
        input = number.orEmpty()
        choice = rules.entries[number] ?: Rule.ALLOW
        removing = remove
        adding = true
    }

    AlertDialog(
        properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
        onDismissRequest = { if (adding) adding = false else close() },
        title = { Text(if (removing && adding) strings.delete else s.rules) },
        text = {
            key(adding) {
                Column(Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (!adding) {
                        Text(s.storage)
                        Button(onClick = { start() }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text(s.add) }
                        rules.entries.forEach { (number, type) ->
                            HorizontalDivider()
                            Text(number + " · " + if (type == Rule.ALLOW) s.allow else s.block,
                                fontWeight = FontWeight.SemiBold)
                            FlowRow {
                                TextButton(enabled = !busy, onClick = { start(number) }) { Text(strings.change) }
                                TextButton(enabled = !busy, onClick = { start(number, true) }) { Text(strings.delete) }
                            }
                        }
                    } else if (removing) {
                        Text(input)
                    } else {
                        OutlinedTextField(value = input, onValueChange = { if (it.length <= 32) input = it },
                            label = { Text(s.number) }, placeholder = { Text("+91 …") },
                            singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Rule.entries.forEach { type ->
                                FilterChip(selected = choice == type, onClick = { choice = type },
                                    label = { Text(if (type == Rule.ALLOW) s.allow else s.block) })
                            }
                        }
                        val number = validRuleNumber(input)
                        if (input.isNotEmpty()) {
                            when {
                                number == null -> Text(s.invalid, color = CsColors.Warn)
                                number != original && number in rules.entries -> Text(s.duplicate, color = CsColors.Warn)
                                else -> Text(number + " · " + if (choice == Rule.ALLOW) s.allow else s.block,
                                    fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            if (adding) TextButton(onClick = { adding = false }) { Text(strings.cancel) }
        },
        confirmButton = {
            val old = original
            val number = validRuleNumber(input)
            val rule = choice
            if (!adding) TextButton(onClick = close) { Text(strings.close) }
            else Button(enabled = !busy && (removing || (number != null && (number == old || number !in rules.entries))),
                onClick = {
                    if (removing && old != null) update { it.remove(old) }
                    else if (number != null) update { it.edit(old, number, rule) }
                    adding = false
                }) { Text(if (removing) strings.delete else strings.save) }
        }
    )
}
