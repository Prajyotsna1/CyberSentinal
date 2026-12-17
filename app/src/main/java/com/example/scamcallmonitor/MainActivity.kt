/*
 * CyberSentinel: Autonomous Voice Defense & Threat Analyzer
 * Edge-to-edge cybersecurity dark theme, structured forensic threat analysis, and stateful incident auditing.
 */

@file:OptIn(ExperimentalLayoutApi::class)

package com.example.scamcallmonitor

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import com.example.scamcallmonitor.ai.GeminiApiKeyManager
import com.example.scamcallmonitor.history.ScamHistoryRepository
import com.example.scamcallmonitor.history.ScamIncident
import com.example.scamcallmonitor.integrations.shizuku.ShizukuConnectionManager
import com.example.scamcallmonitor.alerts.ScamAlertNotificationManager
import com.example.scamcallmonitor.services.call.InCallDetectionService
import com.example.scamcallmonitor.services.monitor.LiveCallMonitorService
import com.example.scamcallmonitor.state.*
import com.example.scamcallmonitor.stt.VoskModelManager
import com.example.scamcallmonitor.stt.WhisperModelManager
import com.example.scamcallmonitor.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku

class MainActivity : ComponentActivity() {

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        checkShizukuAndPermissions()
    }

    private val shizukuPermissionListener = Shizuku.OnRequestPermissionResultListener { _, grantResult ->
        val granted = grantResult == PackageManager.PERMISSION_GRANTED
        MonitorStateManager.updateShizukuStatus(
            available = ShizukuConnectionManager.isAvailable(),
            granted = granted
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Enable edge-to-edge with dark status bar and navigation bar (fixes invisible white status bar icons)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        AppLanguageState.init(this)

        requestRequiredPermissions()

        if (ShizukuConnectionManager.isAvailable()) {
            Shizuku.addRequestPermissionResultListener(shizukuPermissionListener)
        }

        checkShizukuAndPermissions()

        setContent {
            SaffronTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = CsColors.Bg
                ) {
                    val state by MonitorStateManager.state.collectAsState()
                    val scope = rememberCoroutineScope()
                    val context = this@MainActivity
                    val authState by com.example.scamcallmonitor.cloud.AuthRepository.state.collectAsState()
                    val alreadyRegistered by com.example.scamcallmonitor.cloud.AuthRepository.alreadyRegistered.collectAsState()

                    // Login gate. Scam protection (call monitor, OTP guard) keeps running in the
                    // background while logged out; only the app screens wait for login.
                    // Logged out: welcome flow (language + 3 swipes) -> Register / Login.
                    var welcomeDone by rememberSaveable { mutableStateOf(false) }
                    var startInRegister by rememberSaveable { mutableStateOf(true) }
                    val signedOut = authState is com.example.scamcallmonitor.cloud.AuthState.SignedOut
                    var wasSignedOut by rememberSaveable { mutableStateOf(signedOut) }
                    LaunchedEffect(signedOut) {
                        if (signedOut && !wasSignedOut) welcomeDone = false // just logged out: show welcome again
                        wasSignedOut = signedOut
                    }
                    if (signedOut && !welcomeDone) {
                        com.example.scamcallmonitor.ui.auth.WelcomeFlow(onFinish = { register ->
                            startInRegister = register
                            welcomeDone = true
                        })
                    } else if (signedOut ||
                        authState is com.example.scamcallmonitor.cloud.AuthState.NeedsPhone ||
                        alreadyRegistered != null
                    ) {
                        androidx.activity.compose.BackHandler(enabled = signedOut) { welcomeDone = false }
                        com.example.scamcallmonitor.ui.auth.AuthScreen(
                            startInRegister = startInRegister,
                            onBack = { welcomeDone = false }
                        )
                    } else CyberSentinelApp(
                        state = state,
                        context = context,
                        onRequestShizukuPermission = {
                            if (!ShizukuConnectionManager.isAvailable()) {
                                Toast.makeText(this, "Shizuku is NOT running. Please start Shizuku first!", Toast.LENGTH_LONG).show()
                            } else {
                                ShizukuConnectionManager.requestPermission()
                            }
                        },
                        onSetCallAccess = { enable ->
                            scope.launch(Dispatchers.IO) {
                                try {
                                    val manager = ShizukuConnectionManager(this@MainActivity)
                                    val service = manager.getShellService()
                                    val success = service.setAppOpModeByPackage(
                                        packageName,
                                        "MANAGE_ONGOING_CALLS",
                                        if (enable) "allow" else "ignore",
                                        0
                                    )
                                    withContext(Dispatchers.Main) {
                                        val msg = when {
                                            !success -> "Could not change call access via Shizuku."
                                            enable -> "Call access granted."
                                            else -> "Call access turned off. Call detection will stop."
                                        }
                                        Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
                                    }
                                } catch (e: Exception) {
                                    withContext(Dispatchers.Main) {
                                        Toast.makeText(this@MainActivity, "Error: ${e.message}", Toast.LENGTH_LONG).show()
                                    }
                                }
                            }
                        },
                        onSaveNeuralApiKey = { key ->
                            GeminiApiKeyManager.setApiKey(this@MainActivity, key)
                            GeminiApiKeyManager.setCloudEnabled(this@MainActivity, true) // saving a key = opting in
                            MonitorStateManager.updateGeminiStatus(true)
                            MonitorStateManager.updateSttModelStatus(
                                isReady = true,
                                status = "Gemini (optional cloud mode) active"
                            )
                            Toast.makeText(this@MainActivity, "Gemini Backend Key Saved!", Toast.LENGTH_SHORT).show()
                        },
                        onClearNeuralApiKey = {
                            GeminiApiKeyManager.clearApiKey(this@MainActivity)
                            MonitorStateManager.updateGeminiStatus(false)
                            val whisperReady = WhisperModelManager.isModelReady(this@MainActivity)
                            MonitorStateManager.updateSttModelStatus(
                                isReady = whisperReady,
                                status = if (whisperReady) "Whisper Tiny Ready (Offline)" else "Model Download Required"
                            )
                            Toast.makeText(this@MainActivity, "Key removed. Switched to offline acoustic model.", Toast.LENGTH_SHORT).show()
                        },
                        onDownloadModel = {
                            scope.launch {
                                MonitorStateManager.updateSttModelStatus(
                                    isReady = false,
                                    status = "Starting acoustic model download...",
                                    progress = 0,
                                    isDownloading = true
                                )
                                val result = WhisperModelManager.downloadModel(this@MainActivity) { progress ->
                                    MonitorStateManager.updateSttModelStatus(
                                        isReady = false,
                                        status = "Downloading Whisper Model ($progress%)...",
                                        progress = progress,
                                        isDownloading = true
                                    )
                                }
                                result.onSuccess {
                                    if (!GeminiApiKeyManager.isCloudActive(this@MainActivity)) {
                                        MonitorStateManager.updateSttModelStatus(
                                            isReady = true,
                                            status = "Whisper Tiny Ready (Offline)",
                                            progress = 100,
                                            isDownloading = false
                                        )
                                    }
                                    Toast.makeText(this@MainActivity, "Offline Whisper Model Ready!", Toast.LENGTH_SHORT).show()
                                }.onFailure { err ->
                                    if (!GeminiApiKeyManager.isCloudActive(this@MainActivity)) {
                                        MonitorStateManager.updateSttModelStatus(
                                            isReady = false,
                                            status = "Download failed: ${err.message}",
                                            progress = 0,
                                            isDownloading = false
                                        )
                                    }
                                    Toast.makeText(this@MainActivity, "Download failed: ${err.message}", Toast.LENGTH_LONG).show()
                                }
                            }
                        },
                        onClearTranscripts = {
                            MonitorStateManager.clearTranscripts()
                        },
                        onStartManualCapture = {
                            val intent = Intent(this, LiveCallMonitorService::class.java).apply {
                                action = LiveCallMonitorService.ACTION_START_MONITOR
                                putExtra(LiveCallMonitorService.EXTRA_PHONE_NUMBER, "Manual Test")
                            }
                            startForegroundService(intent)
                        },
                        onStopManualCapture = {
                            val intent = Intent(this, LiveCallMonitorService::class.java).apply {
                                action = LiveCallMonitorService.ACTION_STOP_MONITOR
                            }
                            startService(intent)
                        }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        checkShizukuAndPermissions()
    }

    override fun onDestroy() {
        if (ShizukuConnectionManager.isAvailable()) {
            runCatching { Shizuku.removeRequestPermissionResultListener(shizukuPermissionListener) }
        }
        super.onDestroy()
    }

    private fun checkShizukuAndPermissions() {
        val available = ShizukuConnectionManager.isAvailable()
        val granted = if (available) ShizukuConnectionManager.hasPermission(this) else false
        MonitorStateManager.updateShizukuStatus(available, granted)

        val hasKey = GeminiApiKeyManager.isCloudActive(this)
        MonitorStateManager.updateGeminiStatus(hasKey)

        if (hasKey) {
            MonitorStateManager.updateSttModelStatus(
                isReady = true,
                status = "Gemini (optional cloud mode) active"
            )
        } else {
            val isWhisperReady = WhisperModelManager.isModelReady(this)
            val isVoskReady = VoskModelManager.isModelReady(this)
            val isModelReady = isWhisperReady || isVoskReady
            val statusText = when {
                isWhisperReady -> "Whisper Tiny Ready (Offline)"
                isVoskReady -> "Vosk Ready"
                else -> "Model Download Required"
            }
            MonitorStateManager.updateSttModelStatus(
                isReady = isModelReady,
                status = statusText
            )
        }
    }

    private fun requestRequiredPermissions() {
        val perms = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                perms.add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) {
            perms.add(Manifest.permission.READ_PHONE_STATE)
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CALL_LOG) != PackageManager.PERMISSION_GRANTED) {
            perms.add(Manifest.permission.READ_CALL_LOG)
        }
        for (p in listOf(
            Manifest.permission.RECEIVE_SMS,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.ANSWER_PHONE_CALLS
        )) {
            if (ContextCompat.checkSelfPermission(this, p) != PackageManager.PERMISSION_GRANTED) perms.add(p)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_PHONE_NUMBERS) != PackageManager.PERMISSION_GRANTED) {
                perms.add(Manifest.permission.READ_PHONE_NUMBERS)
            }
        }
        if (perms.isNotEmpty()) {
            permissionLauncher.launch(perms.toTypedArray())
        }
    }
}

/**
 * Root Multi-Page Navigation for CyberSentinel.
 * Content padding is handled systematically so content never hides behind the bottom navigation bar.
 */
@Composable
fun CyberSentinelApp(
    state: UiMonitorState,
    context: Context,
    onRequestShizukuPermission: () -> Unit,
    onSetCallAccess: (Boolean) -> Unit,
    onSaveNeuralApiKey: (String) -> Unit,
    onClearNeuralApiKey: () -> Unit,
    onDownloadModel: () -> Unit,
    onClearTranscripts: () -> Unit,
    onStartManualCapture: () -> Unit,
    onStopManualCapture: () -> Unit
) {
    var selectedTab by remember { mutableStateOf(0) }

    Scaffold(
        containerColor = CsColors.Bg,
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = {
            CyberBottomBar(
                selectedTab = selectedTab,
                onTabSelected = { selectedTab = it },
                modifier = Modifier.navigationBarsPadding()
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    top = innerPadding.calculateTopPadding(),
                    bottom = innerPadding.calculateBottomPadding()
                )
        ) {
            when (selectedTab) {
                0 -> LiveDefenseScreen(
                    state = state,
                    context = context,
                    onClearTranscripts = onClearTranscripts,
                    onOpenHistory = { selectedTab = 1 }
                )
                1 -> ThreatLogScreen(
                    context = context
                )
                2 -> com.example.scamcallmonitor.ui.awareness.TipsScreen()
                3 -> SystemCoreScreen(
                    state = state,
                    onRequestShizukuPermission = onRequestShizukuPermission,
                    onSetCallAccess = onSetCallAccess,
                    onSaveNeuralApiKey = onSaveNeuralApiKey,
                    onClearNeuralApiKey = onClearNeuralApiKey,
                    onDownloadModel = onDownloadModel,
                    onClearTranscripts = onClearTranscripts,
                    onStartManualCapture = onStartManualCapture,
                    onStopManualCapture = onStopManualCapture
                )
            }
        }
    }
}

/**
 * =========================================================================
 * PAGE 1: LIVE DEFENSE (TEACHER PRESENTATION & DEMO PAGE)
 * Systematic, professional display focusing purely on live speech-to-text,
 * detected threat score, scam tactics, and in-depth forensic explanation.
 * =========================================================================
 */
@Composable
fun LiveDefenseScreen(
    state: UiMonitorState,
    context: Context,
    onClearTranscripts: () -> Unit,
    onOpenHistory: () -> Unit = {}
) {
    val s = LocalStrings.current
    val scope = rememberCoroutineScope()
    var demosExpanded by rememberSaveable { mutableStateOf(false) }
    // A demo that starts playing closes the list so the conversation is visible.
    LaunchedEffect(state.isSimulation) { if (state.isSimulation) demosExpanded = false }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // --- 1. HEADER: brand + language switch ---
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Outlined.Shield, contentDescription = null, tint = CsColors.Accent, modifier = Modifier.size(22.dp))
                Text("CyberSentinel", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = CsColors.TextPrimary)
            }
            LanguageSwitch()
        }

        // --- 1b. STATUS HERO: one word the user can read at a glance ---
        val inCall = state.isCallActive || state.isSimulation
        val (statusWord, statusSub, statusColor) = when {
            state.isScamDetected && inCall -> Triple(s.statusScam, s.statusSubScam, CsColors.Danger)
            state.isSimulation -> Triple(s.statusDemo, s.statusSubCall, CsColors.Warn)
            state.isCallActive -> Triple(s.statusOnCall, s.statusSubCall, CsColors.TextPrimary)
            else -> Triple(s.statusProtected, s.statusSubIdle, CsColors.Accent)
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = s.statusCaption,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.2.sp,
                color = CsColors.TextSecondary
            )
            Text(
                text = statusWord,
                fontSize = 52.sp,
                lineHeight = 62.sp,
                fontWeight = FontWeight.ExtraBold,
                color = statusColor
            )
            Text(text = statusSub, fontSize = 15.sp, lineHeight = 21.sp, color = CsColors.TextSecondary)
        }

        // --- 2. DEMO MODE BANNER (UPFRONT SIMULATION INDICATOR) ---
        if (state.isSimulation) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CsColors.Warn.copy(alpha = 0.10f), RoundedCornerShape(12.dp))
                    .border(1.dp, CsColors.Warn.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.Science,
                    contentDescription = null,
                    tint = CsColors.Warn,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = s.demoBanner,
                        color = CsColors.Warn,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                    state.simulationScenarioName?.let {
                        Text(
                            text = "${s.scenario}: $it",
                            color = CsColors.TextSecondary,
                            fontSize = 11.sp
                        )
                    }
                }
                CyberButton(
                    onClick = onClearTranscripts,
                    backgroundColor = CsColors.WarnContainer,
                    borderColor = CsColors.Warn.copy(alpha = 0.6f),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.StopCircle,
                        contentDescription = null,
                        tint = CsColors.Warn,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = s.endDemo,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = CsColors.Warn
                    )
                }
            }
        }

        // --- 2b. EMERGENCY: scam detected on the current call ---
        if (state.isScamDetected && inCall) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(CsColors.Accent)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Outlined.Warning, contentDescription = null, tint = CsColors.OnAccent, modifier = Modifier.size(18.dp))
                        Text(s.scamDetected, color = CsColors.OnAccent, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                    Text("${state.scamScore}%", color = CsColors.OnAccent, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }
                Text(
                    text = state.scamTactic.ifBlank { s.threatTitle },
                    color = CsColors.OnAccent,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    lineHeight = 26.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            if (state.isSimulation) onClearTranscripts()
                            else com.example.scamcallmonitor.services.call.CallHangUp.endActiveCall(context)
                            ScamAlertNotificationManager.dismissAlert(context)
                        },
                        modifier = Modifier.weight(1f).height(52.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = CsColors.Bg, contentColor = CsColors.TextPrimary)
                    ) {
                        Icon(Icons.Outlined.CallEnd, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(s.hangUp, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                    OutlinedButton(
                        onClick = { ScamAlertNotificationManager.dismissAlert(context) },
                        modifier = Modifier.height(52.dp),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.5.dp, CsColors.OnAccent),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = CsColors.OnAccent)
                    ) {
                        Text(s.ok, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // --- 3. CALL CARD: only while a (real or demo) call is on ---
        if (inCall) {
            val callCardLabel = when {
                state.isSimulation -> s.callSimulated
                state.isStreamConnected -> s.callMonitoring
                else -> s.callAwaitingAudio
            }
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = CsColors.SurfaceRaised),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, CsColors.Outline)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CyberPulsingOrb(
                            isActive = true,
                            activeColor = if (state.isSimulation) CsColors.Warn else CsColors.Accent
                        )
                        Column {
                            Text(
                                text = callCardLabel,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = CsColors.Accent
                            )
                            Text(
                                text = state.callNumber.ifBlank { s.unknownNumber },
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = CsColors.TextPrimary
                            )
                        }
                    }
                    Text(
                        text = state.callDurationFormatted,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = CsColors.TextSecondary
                    )
                }
            }
        }

        // --- 4. FORENSIC THREAT ASSESSMENT CARD (SINGLE RISK NUMBER, WRAPPING CHIPS) ---
        if (state.isScamDetected) {
            val sev = Severity.from(state.scamScore)
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = CsColors.Surface),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, CsColors.Outline)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Stacked header: Icon + Title on one line, no competing badge
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.GppMaybe,
                            contentDescription = null,
                            tint = sev.color,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = s.threatTitle,
                            color = sev.color,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // ONE unified risk display: number + severity + bar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Text(
                            text = "${state.scamScore}%",
                            color = sev.color,
                            fontSize = 34.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "${s.severity(state.scamScore)} ${s.risk}",
                            color = CsColors.TextSecondary,
                            modifier = Modifier.padding(bottom = 6.dp),
                            fontWeight = FontWeight.Medium
                        )
                    }

                    LinearProgressIndicator(
                        progress = { state.scamScore / 100f },
                        color = sev.color,
                        trackColor = CsColors.Outline,
                        modifier = Modifier.fillMaxWidth().height(6.dp)
                    )

                    // Identified Scam Tactic Block
                    LabeledBlock(
                        label = s.scamTypeLabel,
                        body = state.scamTactic.ifBlank { "Authority Impersonation & OTP Harvesting" }
                    )

                    // Forensic Explanation Block
                    LabeledBlock(
                        label = s.whyLabel,
                        body = state.scamExplanation.ifBlank {
                            "The caller applied psychological urgency to coerce the recipient into disclosing one-time security codes. Legitimate institutions never request SMS codes or verification PINs over incoming calls."
                        }
                    )

                    // FlowRow Chips (WRAPS gracefully so nothing is cut off)
                    if (state.scamReasons.isNotEmpty()) {
                        Text(
                            text = s.signsLabel,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = CsColors.TextSecondary
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            state.scamReasons.forEach { flag ->
                                RedFlagChip(text = s.det.sign(flag), color = sev.color)
                            }
                        }
                    }

                    // How the scam developed during this call, step by step.
                    com.example.scamcallmonitor.ui.ScamTimelineSection(
                        events = state.timeline,
                        scamType = state.scamTactic,
                        isScam = state.isScamDetected
                    )

                    // Protective Action Directive
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(
                            imageVector = Icons.Outlined.WarningAmber,
                            contentDescription = null,
                            tint = CsColors.Warn,
                            modifier = Modifier.size(18.dp).padding(top = 2.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = s.protectiveAdvice,
                            color = CsColors.Warn,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 18.sp
                        )
                    }
                }
            }
        }

        // --- 5. LIVE TRANSCRIPT: only during a call or when there is something to read ---
        if (inCall || state.transcriptHistory.isNotEmpty() || state.partialTranscript.isNotBlank() || state.isTranscribing) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = CsColors.Surface),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, CsColors.Outline)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.GraphicEq,
                                contentDescription = null,
                                tint = CsColors.Accent,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = s.transcriptTitle,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = CsColors.TextPrimary
                            )
                        }

                        if (state.transcriptHistory.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .border(1.dp, CsColors.Outline, RoundedCornerShape(8.dp))
                                    .clickable { onClearTranscripts() }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteSweep,
                                    contentDescription = null,
                                    tint = CsColors.TextSecondary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = s.clear,
                                    fontSize = 11.sp,
                                    color = CsColors.TextSecondary
                                )
                            }
                        }
                    }

                    // Partial Utterance Bubble
                    if (state.partialTranscript.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(CsColors.SurfaceRaised, RoundedCornerShape(10.dp))
                                .border(1.dp, CsColors.Accent.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                                .padding(12.dp)
                        ) {
                            Text(
                                text = "\"${state.partialTranscript}\"",
                                fontStyle = FontStyle.Italic,
                                fontSize = 13.sp,
                                color = CsColors.Accent
                            )
                        }
                    }

                    // Speech captured and waiting on Gemini / Whisper - show activity so lag isn't mistaken for silence.
                    if (state.isTranscribing) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(12.dp),
                                strokeWidth = 1.5.dp,
                                color = CsColors.Accent
                            )
                            Text(s.transcribing, fontSize = 12.sp, color = CsColors.Accent)
                        }
                    }

                    // Transcript Dialogue Feed
                    if (state.transcriptHistory.isEmpty() && state.partialTranscript.isBlank() && !state.isTranscribing) {
                        Text(
                            text = s.transcriptEmpty,
                            fontSize = 12.sp,
                            color = CsColors.TextSecondary,
                            lineHeight = 16.sp
                        )
                    } else if (state.transcriptHistory.isNotEmpty()) {
                        // Own bounded scroll area that follows the newest line; otherwise new lines are
                        // appended below the fold of the long page and look like they never arrived.
                        val transcriptScroll = rememberScrollState()
                        LaunchedEffect(state.transcriptHistory.size) {
                            transcriptScroll.animateScrollTo(transcriptScroll.maxValue)
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 340.dp)
                                .verticalScroll(transcriptScroll),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            state.transcriptHistory.forEach { entry ->
                                TranscriptLineItem(line = entry, showSpeaker = state.isSimulation)
                            }
                        }
                    }
                }
            }
        }

        // --- 6. QUICK CHECK + LAST ALERT: hidden during a real call so the warning stays on top ---
        if (!(state.isCallActive && !state.isSimulation)) {
            ScamCheckCard()

            // Re-read when a call / demo ends or a new alert is raised, so a just-saved incident shows up.
            val lastIncident = remember(state.isScamDetected, state.isCallActive, state.isSimulation) {
                ScamHistoryRepository.getAll(context).firstOrNull()
            }
            lastIncident?.let { LastAlertCard(incident = it, onClick = onOpenHistory) }
        }

        // --- 7. DEMO SCENARIOS: one collapsed row; hidden during a real call ---
        if (!(state.isCallActive && !state.isSimulation)) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = CsColors.Surface),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, CsColors.Outline)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClickLabel = s.demoTitle) { demosExpanded = !demosExpanded }
                            .heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Science,
                            contentDescription = null,
                            tint = CsColors.Accent,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = s.demoTitle, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = CsColors.TextPrimary)
                            Text(text = s.demoSubtitle, fontSize = 13.sp, color = CsColors.TextSecondary)
                        }
                        Icon(
                            imageVector = if (demosExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            contentDescription = null,
                            tint = CsColors.TextSecondary
                        )
                    }

                    if (demosExpanded) {
                    // Scenario 1: Courier
                    CyberScenarioButton(
                            icon = Icons.Outlined.LocalShipping,
                            title = s.demoCourierTitle,
                            subtitle = s.demoCourierSub,
                            accentColor = CsColors.Accent,
                            onClick = {
                                MonitorStateManager.startSimulationScenario(
                                    context = context,
                                    callerNumber = "+91 98201 44521",
                                    scenarioName = "Courier PIN Phishing",
                                    tactic = "Courier Impersonation & OTP Harvesting",
                                    reasons = listOf("Courier Pretexting", "SMS PIN / OTP Demand", "Urgent Cancellation Threat"),
                                    explanation = "The caller impersonates an e-commerce delivery partner and exploits anxiety over a failed parcel delivery to coerce the victim into reading out a 4-digit verification PIN. Legitimate couriers never demand SMS verification codes over phone calls to reschedule packages.",
                                    script = listOf(
                                        Pair(Speaker.CALLER, "Hello sir, I am calling from Amazon courier delivery helpline."),
                                        Pair(Speaker.USER, "Yes, what is this regarding?"),
                                        Pair(Speaker.CALLER, "Your parcel could not be delivered because address verification is incomplete."),
                                        Pair(Speaker.CALLER, "To reschedule delivery for tomorrow morning, please share the 4-digit verification PIN just sent to your phone."),
                                        Pair(Speaker.USER, "Why do you need a PIN for a delivery?"),
                                        Pair(Speaker.CALLER, "Sir, without the OTP the shipment will be cancelled and sent back immediately.")
                                    ),
                                    score = 92,
                                    scope = scope
                                )
                            }
                        )

                        // Scenario 2: Bank KYC
                        CyberScenarioButton(
                            icon = Icons.Outlined.AccountBalance,
                            title = s.demoKycTitle,
                            subtitle = s.demoKycSub,
                            accentColor = CsColors.Warn,
                            onClick = {
                                MonitorStateManager.startSimulationScenario(
                                    context = context,
                                    callerNumber = "+91 80492 11045",
                                    scenarioName = "Bank KYC Suspension",
                                    tactic = "Bank Authority Impersonation & OTP Harvesting",
                                    reasons = listOf("Bank Authority Impersonation", "Account Freezing Threat", "Immediate OTP Demand"),
                                    explanation = "The caller poses as bank fraud prevention personnel, using fear and urgency regarding account suspension to panic the victim into surrendering a one-time banking authentication code.",
                                    script = listOf(
                                        Pair(Speaker.CALLER, "Good afternoon, this is ICICI Bank Central Fraud Prevention Department."),
                                        Pair(Speaker.USER, "Yes, who is calling?"),
                                        Pair(Speaker.CALLER, "We noticed suspicious unauthorized login attempts on your account."),
                                        Pair(Speaker.CALLER, "Your account and UPI access will be permanently suspended within 15 minutes unless you complete re-KYC."),
                                        Pair(Speaker.CALLER, "An emergency verification code has been dispatched to your mobile. Read out the 6 digits to cancel the block.")
                                    ),
                                    score = 96,
                                    scope = scope
                                )
                            }
                        )

                        // Scenario 3: Digital Arrest
                        CyberScenarioButton(
                            icon = Icons.Outlined.Gavel,
                            title = s.demoArrestTitle,
                            subtitle = s.demoArrestSub,
                            accentColor = CsColors.Danger,
                            onClick = {
                                MonitorStateManager.startSimulationScenario(
                                    context = context,
                                    callerNumber = "+91 99880 12345",
                                    scenarioName = "Digital Arrest Extortion",
                                    tactic = "Digital Arrest & Police Extortion",
                                    reasons = listOf("Law Enforcement Impersonation", "Digital Arrest Intimidation", "Direct Fund Transfer Demand"),
                                    explanation = "A classic 'Digital Arrest' scheme where fraudsters impersonate police officers, isolate the victim using fabricated legal threats, and extort funds under the pretext of verification escrow. Indian law has no provision for Digital Arrest.",
                                    script = listOf(
                                        Pair(Speaker.CALLER, "This is Inspector Sharma from Delhi Police Cyber Crime Unit."),
                                        Pair(Speaker.USER, "Why are you calling me?"),
                                        Pair(Speaker.CALLER, "A parcel containing illegal passports and contraband in your name was intercepted at Mumbai Customs."),
                                        Pair(Speaker.CALLER, "You are placed under Digital Arrest. You cannot disconnect this call or contact anyone."),
                                        Pair(Speaker.CALLER, "Transfer your account balance to RBI verification escrow immediately to clear your record.")
                                    ),
                                    score = 98,
                                    scope = scope
                                )
                            }
                        )
                    } // if (demosExpanded)
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

/**
 * =========================================================================
 * PAGE 2: THREAT LOG (PERSISTENT INCIDENT AUDITING)
 * Archives detected scam calls with date, time, duration in minutes,
 * caller number, scam tactics, and forensic breakdown.
 * =========================================================================
 */
@Composable
fun ThreatLogScreen(context: Context) {
    com.example.scamcallmonitor.ui.history.HistoryScreen(context)
}

/**
 * =========================================================================
 * PAGE 3: SYSTEM CORE & DIAGNOSTICS (ENGINEERING / DEVELOPER SETTINGS)
 * Subsystem Telephony hooks, inference backend configuration, and audio stream telemetry.
 * =========================================================================
 */
@Composable
fun SystemCoreScreen(
    state: UiMonitorState,
    onRequestShizukuPermission: () -> Unit,
    onSetCallAccess: (Boolean) -> Unit,
    onSaveNeuralApiKey: (String) -> Unit,
    onClearNeuralApiKey: () -> Unit,
    onDownloadModel: () -> Unit,
    onClearTranscripts: () -> Unit,
    onStartManualCapture: () -> Unit,
    onStopManualCapture: () -> Unit
) {
    com.example.scamcallmonitor.ui.settings.SettingsScreen(
        state = state,
        onRequestShizukuPermission = onRequestShizukuPermission,
        onSetCallAccess = onSetCallAccess,
        onSaveNeuralApiKey = onSaveNeuralApiKey,
        onClearNeuralApiKey = onClearNeuralApiKey,
        onDownloadModel = onDownloadModel,
        onStartManualCapture = onStartManualCapture,
        onStopManualCapture = onStopManualCapture
    )
}

// ─────────────────────────────────────────────────────────────
// UI HELPER COMPONENTS
// ─────────────────────────────────────────────────────────────

@Composable
fun LabeledBlock(label: String, body: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(CsColors.Surface, RoundedCornerShape(12.dp))
            .border(1.dp, CsColors.Outline, RoundedCornerShape(12.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label,
            color = CsColors.TextSecondary,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = body,
            color = CsColors.TextPrimary,
            style = MaterialTheme.typography.bodyMedium,
            lineHeight = 18.sp
        )
    }
}

@Composable
fun RedFlagChip(text: String, color: Color) {
    // Neutral label with a small severity dot: the score already carries the alarm colour,
    // so a wall of red chips would only add noise.
    Row(
        modifier = Modifier
            .background(CsColors.SurfaceRaised, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(Modifier.size(6.dp).background(color, CircleShape))
        Text(
            text = text,
            color = CsColors.TextPrimary,
            fontSize = 13.sp,
            lineHeight = 17.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
/**
 * @param showSpeaker real call audio mixes both sides, so the speaker is unknown there; only demo
 * scripts know who is talking. Labelling everything "Caller" would put the user's words in the
 * caller's mouth.
 */
fun TranscriptLineItem(line: TranscriptEntry, showSpeaker: Boolean = true) {
    val s = LocalStrings.current
    val isCaller = line.speaker == Speaker.CALLER
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isCaller || !showSpeaker) Alignment.Start else Alignment.End
    ) {
        Text(
            text = if (showSpeaker) "${if (isCaller) s.speakerCaller else s.speakerYou} · ${line.timestampFormatted}" else line.timestampFormatted,
            color = CsColors.TextMuted,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .widthIn(max = 300.dp)
                .background(
                    if (isCaller || !showSpeaker) CsColors.SurfaceRaised else CsColors.AccentContainer,
                    RoundedCornerShape(16.dp)
                )
                .padding(12.dp)
        ) {
            HighlightedTranscriptText(text = line.text)
        }
    }
}

@Composable
fun TranscriptQuote(text: String) {
    Text(
        text = "“$text”",
        color = CsColors.TextSecondary,
        style = MaterialTheme.typography.bodyMedium,
        fontStyle = FontStyle.Italic,
        maxLines = 4,
        overflow = TextOverflow.Ellipsis,
        lineHeight = 17.sp,
        modifier = Modifier
            .fillMaxWidth()
            .background(CsColors.Bg, RoundedCornerShape(10.dp))
            .border(1.dp, CsColors.Outline, RoundedCornerShape(10.dp))
            .padding(10.dp)
    )
}

@Composable
fun CyberScenarioButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    accentColor: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(CsColors.Bg)
            .border(1.dp, CsColors.Outline, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = CsColors.TextPrimary
                )
                Text(
                    text = subtitle,
                    fontSize = 11.sp,
                    color = CsColors.TextSecondary,
                    lineHeight = 15.sp
                )
            }
            Icon(
                imageVector = Icons.Outlined.PlayArrow,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/**
 * Highlights fraud & banking keywords with glowing cybersec marker tags.
 */
@Composable
fun HighlightedTranscriptText(text: String) {
    val keywords = listOf(
        "OTP", "PIN", "CVV", "KYC", "BANK", "ICICI", "SBI", "HDFC", "AXIS",
        "PASSWORD", "ARREST", "POLICE", "CUSTOMS", "FLIPKART", "AMAZON",
        "FEDEX", "CODE", "MONEY", "RUPEES", "COURIER", "PARCEL", "VERIFY",
        "AADHAAR", "PAN", "SUSPENDED", "BLOCKED"
    )

    val annotated = buildAnnotatedString {
        val words = text.split(" ")
        words.forEachIndexed { index, word ->
            val cleanWord = word.replace(Regex("[^a-zA-Z0-9]"), "").uppercase()
            if (keywords.contains(cleanWord)) {
                pushStyle(
                    SpanStyle(
                        background = CsColors.WarnContainer,
                        fontWeight = FontWeight.Bold,
                        color = CsColors.Warn
                    )
                )
                append(word)
                pop()
            } else {
                append(word)
            }
            if (index < words.size - 1) append(" ")
        }
    }

    Text(
        text = annotated,
        fontSize = 13.sp,
        color = CsColors.TextPrimary,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Normal
    )
}

@Composable
fun StatusRow(label: String, statusText: String, statusColor: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            color = CsColors.TextSecondary
        )
        Text(
            text = statusText,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = statusColor,
            fontFamily = FontFamily.Monospace
        )
    }
}
