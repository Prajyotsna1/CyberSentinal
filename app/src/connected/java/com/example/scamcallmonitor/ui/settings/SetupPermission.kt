package com.example.scamcallmonitor.ui.settings

import android.app.role.RoleManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.lifecycleScope
import com.example.scamcallmonitor.PrivateEditor
import com.example.scamcallmonitor.BuildConfig
import com.example.scamcallmonitor.state.TestMonitor
import com.example.scamcallmonitor.screening.*
import com.example.scamcallmonitor.ui.*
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
internal fun TourAccess(@Suppress("UNUSED_PARAMETER") monitor: TestMonitor) {
    OptionalAccess(ScreeningStrings(LocalStrings.current).title) {
        ScreeningSettings(screeningOnly = BuildConfig.FLAVOR == "connected", setupOnly = true)
    }
}

@Composable
internal fun ScreeningSettings(screeningOnly: Boolean = true, setupOnly: Boolean = false) {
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

    Column(Modifier.fillMaxWidth().glassPanel().padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (!setupOnly) SectionTitle(s.title, Icons.Outlined.PhoneInTalk)
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (failed) {
            Text(s.failed, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = CsColors.Warn)
            OutlinedButton(onClick = { update() }, enabled = !busy, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(s.retry)
            }
        } else if (current != null) {
            val status = when {
                access == Access.UNAVAILABLE -> s.unavailable
                active -> s.active
                else -> strings.help.off
            }
            Row(Modifier.fillMaxWidth()
                .background(if (active) CsColors.SafeContainer else CsColors.SurfaceRaised, RoundedCornerShape(18.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val tint = if (active) CsColors.Safe else CsColors.TextSecondary
                Icon(if (active) Icons.Outlined.CheckCircle else Icons.Outlined.Info, null,
                    Modifier.size(19.dp), tint)
                Text(s.incoming + " · " + status, Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.labelLarge, color = tint)
            }
            Text(s.disclosure, style = MaterialTheme.typography.bodyMedium, color = CsColors.TextSecondary)
            if (access != Access.UNAVAILABLE) {
                Text(s.replace(if (screeningOnly) "Connected" else "Guard"),
                    style = MaterialTheme.typography.bodyMedium, color = CsColors.TextSecondary)
                if (denied && access == Access.MISSING) {
                    Text(s.denied, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = CsColors.Warn)
                }
                val action = when {
                    access == Access.MISSING -> s.choose
                    active -> s.stop
                    else -> s.enable
                }
                GlowButton(action, enabled = !busy, onClick = {
                    if (access == Access.MISSING) {
                        try {
                            val roles = checkNotNull(context.getSystemService(RoleManager::class.java))
                            launcher.launch(roles.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING))
                        } catch (_: RuntimeException) {
                            denied = true
                            update()
                        }
                    } else update { if (active) it.off() else it.copy(enabled = true, automatic = false) }
                })
            }
            // Editing number rules and automatic rejection belong only in System.
            if (setupOnly) {
                if (active && !automatic) Text(s.allPass, style = MaterialTheme.typography.bodyMedium)
                return@Column
            }
            OutlinedButton(modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                enabled = !busy, onClick = { editing = true }) {
                Icon(Icons.AutoMirrored.Outlined.FormatListBulleted, null, Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(s.rules + " (" + current.entries.size + ")")
            }
            HorizontalDivider()
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                .toggleable(automatic, enabled = active && !busy, role = Role.Switch) { turnOn ->
                    if (turnOn) confirming = true else update { it.copy(automatic = false) }
                }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(s.automatic, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                AppSwitch(checked = automatic, enabled = active && !busy, onCheckedChange = null)
            }
            if (!automatic) Text(s.allPass, style = MaterialTheme.typography.bodyMedium, color = CsColors.TextSecondary)
        }
        if (screeningOnly && !setupOnly) {
            HorizontalDivider()
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(s.controls to Icons.Outlined.PhoneDisabled, s.audio to Icons.Outlined.MicOff,
                    s.hangup to Icons.Outlined.CallEnd).forEach { (label, icon) ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(icon, null, Modifier.size(18.dp), tint = CsColors.TextMuted)
                        Text(label + " · " + s.unavailable, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            Text(s.boundary, style = MaterialTheme.typography.bodyMedium, color = CsColors.TextSecondary)
        }
    }
    if (confirming && active) {
        AlertDialog(onDismissRequest = { confirming = false },
            icon = { Icon(Icons.Outlined.Block, null, tint = CsColors.Warn) },
            title = { Text(s.automatic) },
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
        title = { Text(when {
            !adding -> s.rules
            removing -> strings.delete
            original == null -> s.add
            else -> strings.change
        }) },
        text = {
            key(adding) {
                Column(Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (!adding) {
                        Text(s.storage)
                        GlowButton(s.add, { start() }, icon = Icons.Outlined.Add, enabled = !busy)
                        rules.entries.entries.forEachIndexed { index, (number, type) ->
                            val tint = if (type == Rule.ALLOW) CsColors.Safe else CsColors.Danger
                            Column(Modifier.fillMaxWidth().glassPanel(tint, 18.dp).padding(10.dp)) {
                                Text(number + " · " + if (type == Rule.ALLOW) s.allow else s.block,
                                    style = MaterialTheme.typography.titleMedium, color = tint)
                                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    TextButton(enabled = !busy, onClick = { start(number) },
                                        modifier = Modifier.heightIn(min = 48.dp).semantics {
                                            contentDescription = strings.change + " · " + (index + 1)
                                        }) { Text(strings.change) }
                                    TextButton(enabled = !busy, onClick = { start(number, true) },
                                        modifier = Modifier.heightIn(min = 48.dp).semantics {
                                            contentDescription = strings.delete + " · " + (index + 1)
                                        }) { Text(strings.delete, color = CsColors.Danger) }
                                }
                            }
                        }
                    } else if (removing) {
                        Text(input, Modifier.fillMaxWidth().glassPanel(CsColors.Danger, 18.dp).padding(14.dp),
                            style = MaterialTheme.typography.titleMedium)
                    } else {
                        val number = validRuleNumber(input)
                        PrivateEditor {
                            OutlinedTextField(value = input, onValueChange = { if (it.length <= 32) input = it },
                                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
                                label = { Text(s.number) }, placeholder = { Text("+91 …") },
                                isError = input.isNotEmpty() && (number == null || (number != original && number in rules.entries)),
                                singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
                        }
                        GlassSegments(listOf(s.allow, s.block), if (choice == Rule.ALLOW) 0 else 1, role = Role.RadioButton) {
                            choice = if (it == 0) Rule.ALLOW else Rule.BLOCK
                        }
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
                colors = if (removing) ButtonDefaults.buttonColors(containerColor = CsColors.DangerStrong,
                    contentColor = CsColors.OnDanger) else ButtonDefaults.buttonColors(),
                onClick = {
                    if (removing && old != null) update { it.remove(old) }
                    else if (number != null) update { it.edit(old, number, rule) }
                    adding = false
                }) { Text(if (removing) strings.delete else strings.save) }
        }
    )
}

@Composable
internal fun ScreeningLine() {
    val context = LocalContext.current.applicationContext
    val strings = LocalStrings.current
    val s = remember(strings) { ScreeningStrings(strings) }
    var snapshot by remember { mutableStateOf<Pair<Access, Rules?>?>(null) }
    val scope = rememberCoroutineScope()
    androidx.lifecycle.compose.LifecycleResumeEffect(context) {
        snapshot = null
        val refresh = scope.launch {
            snapshot = withContext(Dispatchers.IO) {
                val rules = runCatching { ScreeningStore(context).update() }.getOrNull()
                context.screeningAccess() to rules
            }
        }
        onPauseOrDispose { refresh.cancel() }
    }
    val current = snapshot
    val rules = current?.second
    val active = current?.first == Access.HELD && rules?.enabled == true
    val label = when {
        current == null -> "…"
        current.first == Access.UNAVAILABLE -> s.unavailable
        rules == null -> s.failed
        !active -> strings.help.off + " · " + strings.navSystem
        rules.automatic -> s.active + " · " + s.automatic
        else -> s.active + " · " + s.allPass
    }
    com.example.scamcallmonitor.ui.ProtectionLine(s.incoming, label, active)
}
