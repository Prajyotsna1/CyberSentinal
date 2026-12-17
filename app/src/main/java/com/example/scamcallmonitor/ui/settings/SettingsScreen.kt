/*
 * CyberSentinel: System tab, redesigned as Settings.
 *
 * 1. Protection status (folder card)   2. Protection rows - each shows its state or the fix
 * 3. Voice & language                  4. Cloud analysis (Gemini toggle + API key)
 * 5. Try it                            6. Developer diagnostics (collapsed, English: for the viva)
 *
 * One row pattern everywhere: icon tile, title + one-line explanation, trailing status/action.
 */

package com.example.scamcallmonitor.ui.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.MarkEmailUnread
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.PhoneInTalk
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.example.scamcallmonitor.ai.GeminiApiKeyManager
import com.example.scamcallmonitor.alerts.ScamOverlayManager
import com.example.scamcallmonitor.alerts.SpokenAlertManager
import com.example.scamcallmonitor.alerts.SpokenMessage
import com.example.scamcallmonitor.detection.OtpCallTrap
import com.example.scamcallmonitor.detection.OtpDetector
import com.example.scamcallmonitor.detection.ScamClassifierHolder
import com.example.scamcallmonitor.state.MonitorStateManager
import com.example.scamcallmonitor.state.UiMonitorState
import com.example.scamcallmonitor.stt.VoskModelManager
import com.example.scamcallmonitor.stt.WhisperModelManager
import com.example.scamcallmonitor.ui.CsColors
import com.example.scamcallmonitor.ui.AppSwitch
import com.example.scamcallmonitor.ui.LanguageSwitch
import com.example.scamcallmonitor.ui.LocalStrings
import com.example.scamcallmonitor.ui.history.FolderSurface
import com.example.scamcallmonitor.ui.history.RiskBar

private const val DEMO_OTP_SMS = "482913 is your OTP for UPI txn of Rs 4,999 to merchant QUICKPAY. Valid 5 min. Do not share."

@Composable
fun SettingsScreen(
    state: UiMonitorState,
    onRequestShizukuPermission: () -> Unit,
    onSetCallAccess: (Boolean) -> Unit,
    onSaveNeuralApiKey: (String) -> Unit,
    onClearNeuralApiKey: () -> Unit,
    onDownloadModel: () -> Unit,
    onStartManualCapture: () -> Unit,
    onStopManualCapture: () -> Unit
) {
    val s = LocalStrings.current
    val context = LocalContext.current

    // Permission / model states, re-read when returning from system settings screens.
    var refresh by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh++ }
    val overlayOk = remember(refresh) { ScamOverlayManager.canDrawOverlays(context) }
    val smsOk = remember(refresh) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED
    }
    val callAccessActual = remember(refresh) { com.example.scamcallmonitor.services.call.CallAccess.isGranted(context) }
    // The change runs asynchronously through Shizuku: show the requested state until it is re-read.
    var callAccessPending by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(callAccessActual, refresh) { callAccessPending = null }
    val callAccessOk = callAccessPending ?: callAccessActual
    // Call monitoring needs both: Shizuku running with permission AND the call-access app-op.
    val monitorOk = state.isShizukuAvailable && state.isShizukuPermissionGranted && callAccessOk
    val scope = rememberCoroutineScope()
    val speechOk = remember(refresh, state.isDownloadingModel, state.sttStatusMessage) {
        WhisperModelManager.isModelReady(context) || VoskModelManager.isModelReady(context)
    }
    val modelOk = ScamClassifierHolder.classifier != null
    val readyCount = listOf(overlayOk, smsOk, monitorOk, speechOk, modelOk).count { it }

    val smsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        refresh++
        if (!granted) context.startActivity(appDetailsIntent(context)) // permanently denied: let them allow it there
    }

    var devExpanded by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Column {
            Text(s.settingsTitle, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = CsColors.TextPrimary)
            Text(s.settingsSubtitle, fontSize = 13.sp, color = CsColors.TextSecondary)
        }

        // --- 0. Account / cloud backup ---
        AccountGroup()

        // --- 1. Status ---
        val allReady = readyCount == 5
        FolderSurface(
            hue = if (allReady) CsColors.Safe else CsColors.Accent,
            tabLabel = s.protectionTab,
            modifier = Modifier.fillMaxWidth(),
            glowStrength = 0.38f
        ) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("$readyCount/5", fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, color = CsColors.TextPrimary)
            }
            Text(s.protectionsReady(readyCount, 5), fontSize = 15.sp, color = CsColors.TextSecondary)
            Spacer(Modifier.height(10.dp))
            RiskBar(score = readyCount * 20, hue = if (allReady) CsColors.Safe else CsColors.Accent, label = "")
        }

        // --- 2. Protection ---
        SettingGroup(s.secProtection) {
            SettingRow(Icons.Outlined.Layers, s.rowOverlay, s.rowOverlaySub) {
                if (overlayOk) StatusPill(s.statusOn, CsColors.Safe)
                else ActionPill(s.statusAllow) { context.startActivity(ScamOverlayManager.overlayPermissionIntent(context)) }
            }
            RowDivider()
            SettingRow(Icons.Outlined.Sms, s.rowOtp, s.rowOtpSub) {
                if (smsOk) StatusPill(s.statusOn, CsColors.Safe)
                else ActionPill(s.statusAllow) { smsLauncher.launch(Manifest.permission.RECEIVE_SMS) }
            }
            RowDivider()
            SettingRow(Icons.Outlined.PhoneInTalk, s.rowMonitor, s.rowMonitorSub) {
                if (monitorOk) StatusPill(s.statusConnected, CsColors.Safe)
                else ActionPill(s.statusSetUp) { devExpanded = true }
            }
            RowDivider()
            SettingRow(Icons.Outlined.Mic, s.rowSpeech, s.rowSpeechSub) {
                when {
                    speechOk -> StatusPill(s.statusReady, CsColors.Safe)
                    state.isDownloadingModel -> StatusPill(s.statusDownloading(state.sttDownloadProgress), CsColors.Accent)
                    else -> ActionPill(s.statusDownload, onClick = onDownloadModel)
                }
            }
            RowDivider()
            SettingRow(
                Icons.Outlined.Psychology,
                s.rowModel,
                if (modelOk) s.rowModelReady else s.rowModelRulesOnly
            ) {
                if (modelOk) StatusPill(s.statusReady, CsColors.Safe) else StatusPill(s.rowModelRulesOnly, CsColors.Warn)
            }
        }

        // --- 3. Voice & language ---
        var voiceOn by remember { mutableStateOf(SpokenAlertManager.isEnabled(context)) }
        SettingGroup(s.secVoice) {
            SettingRow(Icons.Outlined.Translate, s.rowLanguage, null) { LanguageSwitch() }
            RowDivider()
            SettingRow(Icons.Outlined.VolumeUp, s.rowSpokenWarning, s.rowSpokenWarningSub) {
                AppSwitch(checked = voiceOn, onCheckedChange = {
                    voiceOn = it
                    SpokenAlertManager.setEnabled(context, it)
                })
            }
            RowDivider()
            SettingRow(Icons.Outlined.GraphicEq, s.previewVoice, null) {
                ActionPill(s.tryIt, enabled = voiceOn) { SpokenAlertManager.speak(context, SpokenMessage.OTP_DURING_CALL) }
            }
        }

        // --- 4. Cloud analysis ---
        GeminiGroup(state, onSaveNeuralApiKey, onClearNeuralApiKey)

        // --- 5. Try it ---
        SettingGroup(s.secTry) {
            SettingRow(Icons.Outlined.Science, s.rowTestOtp, s.rowTestOtpSub) {
                ActionPill(s.tryIt) {
                    val otp = OtpDetector.analyze(DEMO_OTP_SMS) ?: return@ActionPill
                    OtpCallTrap.trigger(
                        context,
                        callerNumber = state.callNumber.ifBlank { "+91 98765 43210" },
                        smsSender = "AX-HDFCBK",
                        otp = otp,
                        recordThreat = false
                    )
                    if (!overlayOk) Toast.makeText(context, s.rowOverlay + " · " + s.statusAllow, Toast.LENGTH_LONG).show()
                }
            }
        }

        // --- 6. Developer diagnostics (English, technical) ---
        DeveloperSection(
            state = state,
            expanded = devExpanded,
            onToggle = { devExpanded = !devExpanded },
            callAccessGranted = callAccessOk,
            onRequestShizukuPermission = onRequestShizukuPermission,
            shizukuReady = state.isShizukuAvailable && state.isShizukuPermissionGranted,
            onSetCallAccess = { enable ->
                callAccessPending = enable
                onSetCallAccess(enable)
                scope.launch {
                    delay(1200)
                    refresh++
                }
            },
            onStartManualCapture = onStartManualCapture,
            onStopManualCapture = onStopManualCapture
        )
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun GeminiGroup(
    state: UiMonitorState,
    onSaveKey: (String) -> Unit,
    onClearKey: () -> Unit
) {
    val s = LocalStrings.current
    val context = LocalContext.current
    var keyVersion by remember { mutableIntStateOf(0) }
    val hasKey = remember(keyVersion, state.isGeminiEnabled) { GeminiApiKeyManager.hasValidKey(context) }
    var cloudOn by remember(hasKey) { mutableStateOf(GeminiApiKeyManager.isCloudEnabled(context) && hasKey) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var keyInput by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(hasKey) { if (!hasKey) editing = true }

    SettingGroup(s.secCloud) {
        SettingRow(Icons.Outlined.CloudQueue, s.rowGemini, if (hasKey) s.rowGeminiSub else s.geminiNoKey) {
            AppSwitch(
                checked = cloudOn,
                enabled = hasKey,
                onCheckedChange = {
                    cloudOn = it
                    GeminiApiKeyManager.setCloudEnabled(context, it)
                    MonitorStateManager.updateGeminiStatus(it)
                }
            )
        }
        RowDivider()
        if (hasKey && !editing) {
            SettingRow(Icons.Outlined.Key, s.apiKeySaved, "••••••••••••") {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { editing = true }) { Text(s.change, color = CsColors.Accent, fontWeight = FontWeight.SemiBold) }
                    TextButton(onClick = {
                        onClearKey()
                        keyVersion++
                        cloudOn = false
                    }) { Text(s.remove, color = CsColors.Danger, fontWeight = FontWeight.SemiBold) }
                }
            }
        } else {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = keyInput,
                    onValueChange = { keyInput = it },
                    label = { Text(s.apiKeyLabel) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    if (hasKey) TextButton(onClick = { editing = false; keyInput = "" }) {
                        Text(s.cancel, color = CsColors.TextSecondary)
                    }
                    ActionPill(s.save, enabled = keyInput.isNotBlank()) {
                        onSaveKey(keyInput.trim())
                        keyInput = ""
                        editing = false
                        keyVersion++
                        cloudOn = true
                    }
                }
            }
        }
    }
}

@Composable
private fun DeveloperSection(
    state: UiMonitorState,
    expanded: Boolean,
    onToggle: () -> Unit,
    callAccessGranted: Boolean,
    shizukuReady: Boolean,
    onRequestShizukuPermission: () -> Unit,
    onSetCallAccess: (Boolean) -> Unit,
    onStartManualCapture: () -> Unit,
    onStopManualCapture: () -> Unit
) {
    val s = LocalStrings.current
    SettingGroup(title = null) {
        Row(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onToggle),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.weight(1f)) {
                SettingRow(Icons.Outlined.Build, s.secDeveloper, s.devSubtitle) {}
            }
            Icon(
                if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentDescription = null,
                tint = CsColors.TextSecondary,
                modifier = Modifier.padding(end = 14.dp)
            )
        }
        if (expanded) {
            RowDivider()
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                DiagRow(
                    "Shizuku bridge",
                    when {
                        !state.isShizukuAvailable -> "Not running"
                        state.isShizukuPermissionGranted -> "Connected"
                        else -> "Permission needed"
                    },
                    when {
                        !state.isShizukuAvailable -> CsColors.Danger
                        state.isShizukuPermissionGranted -> CsColors.Safe
                        else -> CsColors.Warn
                    }
                )
                // Switch: on = allow MANAGE_ONGOING_CALLS (call detection works), off = ignore.
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Call access (AppOp)", fontSize = 14.sp, color = CsColors.TextSecondary)
                        Text(
                            when {
                                !shizukuReady -> "Needs Shizuku"
                                callAccessGranted -> "Granted · call detection on"
                                else -> "Off · calls are not detected"
                            },
                            fontSize = 12.sp,
                            color = if (callAccessGranted) CsColors.Safe else CsColors.Warn
                        )
                    }
                    AppSwitch(
                        checked = callAccessGranted,
                        enabled = shizukuReady,
                        onCheckedChange = onSetCallAccess
                    )
                }
                DiagRow(
                    "Call hook",
                    if (state.isCallActive || state.isSimulation) "Active" else "Idle",
                    if (state.isCallActive || state.isSimulation) CsColors.Safe else CsColors.TextSecondary
                )
                DiagRow(
                    "Audio stream",
                    if (state.isStreamConnected) "Connected · ${state.activeCodec}" else "Disconnected",
                    if (state.isStreamConnected) CsColors.Safe else CsColors.TextSecondary
                )
                DiagRow(
                    "Speech-to-text",
                    when {
                        state.isGeminiEnabled -> "Gemini (cloud)"
                        state.isSttModelReady -> "Offline model"
                        else -> "Not ready"
                    },
                    if (state.isSttModelReady) CsColors.Safe else CsColors.Warn
                )
                DiagRow("Last offline score", "${state.offlineScore}%", CsColors.TextSecondary)

                Spacer(Modifier.height(4.dp))
                if (!state.isShizukuPermissionGranted) DevButton("Request Shizuku permission", CsColors.Accent, onRequestShizukuPermission)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f)) { DevButton("Start stream test", CsColors.Safe, onStartManualCapture) }
                    Box(Modifier.weight(1f)) { DevButton("Stop stream test", CsColors.Danger, onStopManualCapture) }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(CsColors.Bg)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text("STREAM TELEMETRY", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = CsColors.TextSecondary)
                    Text(
                        "Packets ${state.totalPacketsReceived} · Bytes ${state.totalBytesReceived} · Codec ${state.activeCodec}",
                        fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = CsColors.TextPrimary
                    )
                    state.lastPacket?.let { p ->
                        Text(
                            "Last #${p.sequenceNumber} · ${p.sizeBytes}B · Δ${p.deltaMs}ms",
                            fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = CsColors.Accent
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Account
// ---------------------------------------------------------------------------------------------

@Composable
private fun AccountGroup() {
    val s = LocalStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val auth by com.example.scamcallmonitor.cloud.AuthRepository.state.collectAsState()
    val lastSync by com.example.scamcallmonitor.cloud.AuthRepository.lastSync.collectAsState()
    var syncing by remember { mutableStateOf(false) }
    var confirmLogout by remember { mutableStateOf(false) }

    SettingGroup(s.secAccount) {
        when (val a = auth) {
            is com.example.scamcallmonitor.cloud.AuthState.SignedIn -> {
                SettingRow(Icons.Outlined.AccountCircle, a.name.ifBlank { a.email }, "${a.email} · ${a.phone}") {}
                RowDivider()
                if (!a.emailVerified) {
                    SettingRow(Icons.Outlined.MarkEmailUnread, s.authEmailNotVerified, s.authVerifyEmailSent(a.email)) {
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            ActionPill(s.authIveVerified) {
                                scope.launch { com.example.scamcallmonitor.cloud.AuthRepository.refreshEmailVerified() }
                            }
                            ActionPill(s.authResendLink) {
                                scope.launch {
                                    runCatching { com.example.scamcallmonitor.cloud.AuthRepository.resendEmailVerification() }
                                        .onSuccess { Toast.makeText(context, s.authLinkSent, Toast.LENGTH_SHORT).show() }
                                }
                            }
                        }
                    }
                    RowDivider()
                }
                SettingRow(
                    Icons.Outlined.CloudDone,
                    s.cloudBackup,
                    lastSync?.let { s.cloudBackupSub(it.uploaded) }
                ) {
                    ActionPill(if (syncing) "…" else s.syncNow, enabled = !syncing) {
                        syncing = true
                        com.example.scamcallmonitor.cloud.AuthRepository.syncInBackground(context) { r ->
                            android.os.Handler(android.os.Looper.getMainLooper()).post {
                                syncing = false
                                Toast.makeText(context, if (r.isSuccess) s.syncDone else s.syncFailed, Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                }
                RowDivider()
                SettingRow(Icons.AutoMirrored.Outlined.Logout, s.logout, null) {
                    ActionPill(s.logout) { confirmLogout = true }
                }
            }
            else -> SettingRow(Icons.Outlined.CloudOff, s.cloudBackup, s.cloudNotSetUp) {}
        }
    }

    if (confirmLogout) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmLogout = false },
            text = { Text(s.logoutConfirm) },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    confirmLogout = false
                    scope.launch { com.example.scamcallmonitor.cloud.AuthRepository.signOut(context) }
                }) { Text(s.logout, color = CsColors.Danger) }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { confirmLogout = false }) { Text(s.cancel) }
            },
            containerColor = CsColors.Surface
        )
    }
}

// Building blocks
// ---------------------------------------------------------------------------------------------

@Composable
private fun SettingGroup(title: String?, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (title != null) Text(
            text = title,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.5.sp,
            color = CsColors.TextSecondary,
            modifier = Modifier.padding(start = 4.dp)
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(CsColors.Surface)
                .border(1.dp, CsColors.Outline, RoundedCornerShape(18.dp)),
            content = content
        )
    }
}

@Composable
private fun SettingRow(icon: ImageVector, title: String, subtitle: String?, trailing: @Composable () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(CsColors.AccentContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = CsColors.Accent, modifier = Modifier.size(20.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = CsColors.TextPrimary)
            if (subtitle != null) {
                Text(subtitle, fontSize = 13.sp, lineHeight = 17.sp, color = CsColors.TextSecondary)
            }
        }
        trailing()
    }
}

@Composable
private fun RowDivider() {
    Box(
        modifier = Modifier
            .padding(start = 64.dp)
            .fillMaxWidth()
            .height(1.dp)
            .background(CsColors.Divider)
    )
}

@Composable
private fun StatusPill(text: String, color: Color) {
    Text(
        text = text,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        color = color,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 10.dp, vertical = 6.dp)
    )
}

@Composable
private fun ActionPill(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (enabled) CsColors.Accent else CsColors.SurfaceRaised)
            .clickable(enabled = enabled, onClick = onClick)
            .defaultMinSize(minHeight = 40.dp)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = if (enabled) CsColors.OnAccent else CsColors.TextMuted,
            maxLines = 1
        )
    }
}

/** Label left, status pill right; fixed proportions so every row lines up. */
@Composable
private fun DiagRow(label: String, value: String, color: Color) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 36.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(label, fontSize = 14.sp, color = CsColors.TextSecondary, modifier = Modifier.weight(1f), maxLines = 1)
        StatusPill(value, color)
    }
}

@Composable
private fun DevButton(label: String, color: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .border(1.dp, color.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .defaultMinSize(minHeight = 44.dp)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = color, maxLines = 1)
    }
}

private fun appDetailsIntent(context: Context) =
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
