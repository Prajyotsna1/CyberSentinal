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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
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

        requestRequiredPermissions()

        if (ShizukuConnectionManager.isAvailable()) {
            Shizuku.addRequestPermissionResultListener(shizukuPermissionListener)
        }

        checkShizukuAndPermissions()

        setContent {
            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = CsColors.Bg
                ) {
                    val state by MonitorStateManager.state.collectAsState()
                    val scope = rememberCoroutineScope()
                    val context = this@MainActivity

                    CyberSentinelApp(
                        state = state,
                        context = context,
                        onRequestShizukuPermission = {
                            if (!ShizukuConnectionManager.isAvailable()) {
                                Toast.makeText(this, "Shizuku is NOT running. Please start Shizuku first!", Toast.LENGTH_LONG).show()
                            } else {
                                ShizukuConnectionManager.requestPermission()
                            }
                        },
                        onGrantAppOps = {
                            scope.launch(Dispatchers.IO) {
                                try {
                                    val manager = ShizukuConnectionManager(this@MainActivity)
                                    val service = manager.getShellService()
                                    val success = service.grantAppOpByPackage(
                                        packageName,
                                        "MANAGE_ONGOING_CALLS",
                                        0
                                    )
                                    withContext(Dispatchers.Main) {
                                        if (success) {
                                            Toast.makeText(this@MainActivity, "AppOp MANAGE_ONGOING_CALLS granted!", Toast.LENGTH_SHORT).show()
                                        } else {
                                            Toast.makeText(this@MainActivity, "Failed to grant AppOp via Shizuku.", Toast.LENGTH_SHORT).show()
                                        }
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
                            MonitorStateManager.updateGeminiStatus(true)
                            MonitorStateManager.updateSttModelStatus(
                                isReady = true,
                                status = "Gemini Cloud STT Active"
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
                                    if (!GeminiApiKeyManager.hasValidKey(this@MainActivity)) {
                                        MonitorStateManager.updateSttModelStatus(
                                            isReady = true,
                                            status = "Whisper Tiny Ready (Offline)",
                                            progress = 100,
                                            isDownloading = false
                                        )
                                    }
                                    Toast.makeText(this@MainActivity, "Offline Whisper Model Ready!", Toast.LENGTH_SHORT).show()
                                }.onFailure { err ->
                                    if (!GeminiApiKeyManager.hasValidKey(this@MainActivity)) {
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

        val hasKey = GeminiApiKeyManager.hasValidKey(this)
        MonitorStateManager.updateGeminiStatus(hasKey)

        if (hasKey) {
            MonitorStateManager.updateSttModelStatus(
                isReady = true,
                status = "Gemini Cloud STT Active"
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
    onGrantAppOps: () -> Unit,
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
                    onClearTranscripts = onClearTranscripts
                )
                1 -> ThreatLogScreen(
                    context = context
                )
                2 -> SystemCoreScreen(
                    state = state,
                    onRequestShizukuPermission = onRequestShizukuPermission,
                    onGrantAppOps = onGrantAppOps,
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
    onClearTranscripts: () -> Unit
) {
    var isSimulationsExpanded by remember { mutableStateOf(true) }
    val scope = rememberCoroutineScope()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // --- 1. CLEAN APP HEADER ---
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f, fill = false)) {
                Text(
                    text = "CyberSentinel",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = CsColors.TextPrimary,
                    letterSpacing = (-0.3).sp
                )
                Text(
                    text = "Autonomous Voice Defense & Threat Analyzer",
                    fontSize = 11.sp,
                    color = CsColors.TextSecondary
                )
            }
            Spacer(modifier = Modifier.width(10.dp))

            val statusText = when {
                state.isSimulation -> "DEMO SIM"
                state.isScamDetected -> "THREAT"
                state.isCallActive -> "LIVE CALL"
                else -> "PROTECTED"
            }
            val statusColor = when {
                state.isSimulation -> CsColors.Warn
                state.isScamDetected -> CsColors.Danger
                state.isCallActive -> CsColors.Warn
                else -> CsColors.Safe
            }
            CyberBadge(
                text = statusText,
                backgroundColor = statusColor.copy(alpha = 0.12f),
                textColor = statusColor,
                borderColor = statusColor.copy(alpha = 0.5f)
            )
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
                        text = "Demo Mode · Simulated Call Session",
                        color = CsColors.Warn,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                    state.simulationScenarioName?.let {
                        Text(
                            text = "Scenario: $it",
                            color = CsColors.TextSecondary,
                            fontSize = 11.sp
                        )
                    }
                }
                CyberButton(
                    onClick = onClearTranscripts,
                    backgroundColor = Color(0xFF261914),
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
                        text = "End Sim",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = CsColors.Warn
                    )
                }
            }
        }

        // --- 2b. EMERGENCY SCAM DETECTED ACTION BANNER ---
        if (state.isScamDetected && (state.isCallActive || state.isSimulation)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF2E0D0D), RoundedCornerShape(12.dp))
                    .border(1.5.dp, CsColors.Danger, RoundedCornerShape(12.dp))
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.Warning,
                    contentDescription = null,
                    tint = CsColors.Danger,
                    modifier = Modifier.size(26.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "🚨 SCAM DETECTED (${state.scamScore}% RISK)",
                        color = CsColors.Danger,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                    Text(
                        text = if (state.scamTactic.isNotBlank()) state.scamTactic else "Fraudulent behavior detected",
                        color = CsColors.TextPrimary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                CyberButton(
                    onClick = {
                        InCallDetectionService.disconnectCurrentCall()
                        ScamAlertNotificationManager.dismissAlert(context)
                        if (state.isSimulation) {
                            onClearTranscripts()
                        }
                    },
                    backgroundColor = CsColors.Danger,
                    borderColor = Color.Red,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text("🔴 CUT CALL", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                }
                Spacer(modifier = Modifier.width(6.dp))
                CyberButton(
                    onClick = {
                        ScamAlertNotificationManager.dismissAlert(context)
                    },
                    backgroundColor = Color(0xFF1F1414),
                    borderColor = CsColors.TextSecondary.copy(alpha = 0.5f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Text("OK", color = CsColors.TextSecondary, fontSize = 11.sp)
                }
            }
        }

        // --- 3. CALL STATUS CARD (STATE-AWARE COPY) ---
        val callCardLabel = when {
            state.isSimulation -> "Simulated call in progress"
            state.isStreamConnected -> "Monitoring active cellular call"
            state.isCallActive -> "Call detected · audio hook awaiting stream"
            else -> "No active call"
        }
        val isCallEngaged = state.isCallActive || state.isSimulation

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = if (isCallEngaged) Color(0xFF101726) else CsColors.Surface
            ),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(
                1.dp,
                if (isCallEngaged) CsColors.Accent.copy(alpha = 0.5f) else CsColors.Outline
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CyberPulsingOrb(
                        isActive = isCallEngaged,
                        activeColor = if (state.isSimulation) CsColors.Warn else CsColors.Accent
                    )
                    Column {
                        Text(
                            text = callCardLabel,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isCallEngaged) CsColors.Accent else CsColors.TextSecondary
                        )
                        if (isCallEngaged) {
                            Text(
                                text = state.callNumber.ifBlank { "Unknown Incoming" },
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = CsColors.TextPrimary,
                                fontFamily = FontFamily.Monospace
                            )
                        } else {
                            Text(
                                text = "Standing by for incoming calls",
                                fontSize = 12.sp,
                                color = CsColors.TextSecondary
                            )
                        }
                    }
                }

                if (isCallEngaged) {
                    Text(
                        text = state.callDurationFormatted,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = CsColors.TextPrimary
                    )
                }
            }
        }

        // --- 4. FORENSIC THREAT ASSESSMENT CARD (SINGLE RISK NUMBER, WRAPPING CHIPS) ---
        if (state.isScamDetected) {
            val sev = Severity.from(state.scamScore)
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = sev.color.copy(alpha = 0.08f)),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, sev.color.copy(alpha = 0.55f))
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
                            text = "Voice phishing detected",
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
                            text = "${sev.label} risk",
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
                        label = "Identified tactic",
                        body = state.scamTactic.ifBlank { "Authority Impersonation & OTP Harvesting" }
                    )

                    // Forensic Explanation Block
                    LabeledBlock(
                        label = "Why this is a scam",
                        body = state.scamExplanation.ifBlank {
                            "The caller applied psychological urgency to coerce the recipient into disclosing one-time security codes. Legitimate institutions never request SMS codes or verification PINs over incoming calls."
                        }
                    )

                    // FlowRow Chips (WRAPS gracefully so nothing is cut off)
                    if (state.scamReasons.isNotEmpty()) {
                        Text(
                            text = "Observed indicators:",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = CsColors.TextSecondary
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            state.scamReasons.forEach { flag ->
                                RedFlagChip(text = flag, color = sev.color)
                            }
                        }
                    }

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
                            text = "Do not share OTP, PIN, or banking credentials. Terminate the call immediately.",
                            color = CsColors.Warn,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            lineHeight = 18.sp
                        )
                    }
                }
            }
        } else {
            // Idle Defense Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = CsColors.Surface),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, CsColors.Outline)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Shield,
                        contentDescription = null,
                        tint = if (state.isStreamConnected) CsColors.Safe else CsColors.TextSecondary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        val (title, body) = if (state.isStreamConnected)
                            Pair("Analysing call audio", "Listening for urgency, impersonation and credential requests.")
                        else
                            Pair("Standing by", "Analysis starts automatically when call audio is available.")

                        Text(
                            text = title,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = CsColors.TextPrimary
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = body,
                            fontSize = 12.sp,
                            color = CsColors.TextSecondary,
                            lineHeight = 16.sp
                        )
                    }
                }
            }
        }

        // --- 5. LIVE SPEECH-TO-TEXT STREAM (SPEAKER LABELS, TIME-STAGGERED BUBBLES) ---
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
                            text = "Live Transcript",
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
                                text = "Clear",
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
                            .background(Color(0xFF1B2230), RoundedCornerShape(10.dp))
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

                // Transcript Dialogue Feed
                if (state.transcriptHistory.isEmpty() && state.partialTranscript.isBlank()) {
                    Text(
                        text = "Awaiting dialogue. During active calls or simulations, recognized speech will appear here with speaker tags and highlighted keywords.",
                        fontSize = 12.sp,
                        color = CsColors.TextSecondary,
                        lineHeight = 16.sp
                    )
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        state.transcriptHistory.forEach { entry ->
                            TranscriptLineItem(line = entry)
                        }
                    }
                }
            }
        }

        // --- 6. DEMO THREAT SCENARIOS (UPFRONT SIMULATOR SUITE) ---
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
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Science,
                        contentDescription = null,
                        tint = CsColors.Accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Demo Threat Scenarios",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = CsColors.TextPrimary
                    )
                }

                Text(
                    text = "Select a scenario to simulate a conversation at normal speaking pace:",
                    fontSize = 11.sp,
                    color = CsColors.TextSecondary
                )

                // Scenario 1: Courier
                CyberScenarioButton(
                        icon = Icons.Outlined.LocalShipping,
                        title = "Courier Delivery PIN Phishing",
                        subtitle = "Impersonates parcel courier demanding SMS PIN to reschedule",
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
                        title = "Bank KYC Account Suspension",
                        subtitle = "Manufactures urgency threatening account freeze without immediate OTP",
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
                        title = "Digital Arrest Extortion",
                        subtitle = "Fake police officer isolates victim demanding funds under legal threat",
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
    var incidents by remember { mutableStateOf(ScamHistoryRepository.getAll(context)) }
    var selectedIncidentForDetail by remember { mutableStateOf<ScamIncident?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // --- HEADER ---
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f, fill = false)) {
                Text(
                    text = "Incident Threat Log",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = CsColors.TextPrimary,
                    letterSpacing = (-0.3).sp
                )
                Text(
                    text = "${incidents.size} Recorded Fraud & Phishing Interceptions",
                    fontSize = 11.sp,
                    color = CsColors.TextSecondary
                )
            }

            if (incidents.isNotEmpty()) {
                CyberButton(
                    onClick = {
                        ScamHistoryRepository.clear(context)
                        incidents = emptyList()
                    },
                    backgroundColor = Color(0xFF261215),
                    borderColor = CsColors.Danger.copy(alpha = 0.4f),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteSweep,
                        contentDescription = null,
                        tint = CsColors.Danger,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Clear All", fontSize = 11.sp, color = CsColors.Danger)
                }
            }
        }

        if (incidents.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = CsColors.Surface),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, CsColors.Outline)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp, horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Shield,
                        contentDescription = null,
                        tint = CsColors.TextSecondary,
                        modifier = Modifier.size(36.dp)
                    )
                    Text(
                        text = "No Threat Incidents Recorded",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = CsColors.TextPrimary
                    )
                    Text(
                        text = "Detected fraudulent calls will automatically be archived here with duration, caller number, and tactical breakdown.",
                        fontSize = 12.sp,
                        color = CsColors.TextSecondary,
                        lineHeight = 16.sp
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    CyberButton(
                        onClick = {
                            incidents = ScamHistoryRepository.seedDefaultsIfEmpty(context)
                        },
                        backgroundColor = Color(0xFF142233),
                        borderColor = CsColors.Accent.copy(alpha = 0.5f)
                    ) {
                        Text("Seed Sample Threat Incidents", fontSize = 12.sp, color = CsColors.Accent)
                    }
                }
            }
        } else {
            // Incidents List (Tappable for full detail modal)
            incidents.forEach { incident ->
                val sev = Severity.from(incident.scamScore)
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { selectedIncidentForDetail = incident },
                    colors = CardDefaults.cardColors(containerColor = CsColors.Surface),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, if (incident.scamScore >= 80) sev.color.copy(alpha = 0.5f) else CsColors.Outline)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Header Row: Date & Score Badge
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = incident.dateTimeFormatted,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                color = CsColors.TextSecondary,
                                fontWeight = FontWeight.Medium
                            )
                            CyberBadge(
                                text = "${incident.scamScore}% RISK · ${incident.urgencyLevel}",
                                backgroundColor = sev.color.copy(alpha = 0.12f),
                                textColor = sev.color,
                                borderColor = sev.color.copy(alpha = 0.5f)
                            )
                        }

                        // Caller & Duration
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Phone,
                                    contentDescription = null,
                                    tint = CsColors.TextSecondary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = incident.phoneNumber,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = CsColors.TextPrimary,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Timer,
                                    contentDescription = null,
                                    tint = CsColors.Accent,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = incident.durationFormatted,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = CsColors.Accent,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }

                        // Scam Tactic / Type
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF1B1B26), RoundedCornerShape(8.dp))
                                .border(1.dp, CsColors.Outline, RoundedCornerShape(8.dp))
                                .padding(8.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "SCAM CATEGORY / TACTIC:",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = CsColors.TextSecondary
                                )
                                Text(
                                    text = incident.scamType,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = CsColors.TextPrimary
                                )
                            }
                        }

                        // Explanation
                        Text(
                            text = incident.explanation,
                            fontSize = 12.sp,
                            color = CsColors.TextSecondary,
                            lineHeight = 16.sp,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )

                        // Wrapping Tactics Chips
                        if (incident.tacticsUsed.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                incident.tacticsUsed.forEach { tag ->
                                    RedFlagChip(text = tag, color = sev.color)
                                }
                            }
                        }

                        // High-contrast Quote Snippet
                        if (incident.transcriptSnippet.isNotBlank()) {
                            TranscriptQuote(text = incident.transcriptSnippet)
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }

    // Modal dialog when tapping an incident card
    selectedIncidentForDetail?.let { incident ->
        val sev = Severity.from(incident.scamScore)
        Dialog(onDismissRequest = { selectedIncidentForDetail = null }) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF141922),
                border = BorderStroke(1.dp, sev.color.copy(alpha = 0.7f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF141922))
                        .padding(18.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.GppMaybe, null, tint = sev.color, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Incident Audit Detail", fontWeight = FontWeight.Bold, color = CsColors.TextPrimary)
                        }
                        Text("${incident.scamScore}%", color = sev.color, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                    }

                    LabeledBlock("Caller & Timestamp", "${incident.phoneNumber} · ${incident.dateTimeFormatted} (${incident.durationFormatted})")
                    LabeledBlock("Identified Tactic", incident.scamType)
                    LabeledBlock("Forensic Explanation", incident.explanation)

                    if (incident.transcriptSnippet.isNotBlank()) {
                        LabeledBlock("Transcript Snippet", "“${incident.transcriptSnippet}”")
                    }

                    CyberButton(
                        onClick = { selectedIncidentForDetail = null },
                        modifier = Modifier.fillMaxWidth(),
                        backgroundColor = Color(0xFF1B2230),
                        borderColor = CsColors.Outline
                    ) {
                        Text("Close", color = CsColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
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
    onGrantAppOps: () -> Unit,
    onSaveNeuralApiKey: (String) -> Unit,
    onClearNeuralApiKey: () -> Unit,
    onDownloadModel: () -> Unit,
    onClearTranscripts: () -> Unit,
    onStartManualCapture: () -> Unit,
    onStopManualCapture: () -> Unit
) {
    var isDiagnosticsExpanded by remember { mutableStateOf(!state.isShizukuPermissionGranted) }
    var apiKeyInput by remember { mutableStateOf("") }
    var isEditingKey by remember { mutableStateOf(!state.isGeminiEnabled) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // --- 1. HEADER ---
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f, fill = false)) {
                Text(
                    text = "System Core & Diagnostics",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = CsColors.TextPrimary,
                    letterSpacing = (-0.3).sp
                )
                Text(
                    text = "Telephony Subsystem & Inference Architecture",
                    fontSize = 11.sp,
                    color = CsColors.TextSecondary
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            CyberBadge(
                text = "ENGINEERING",
                backgroundColor = Color(0xFF142033),
                textColor = CsColors.Accent,
                borderColor = CsColors.Accent.copy(alpha = 0.5f)
            )
        }

        // --- 2. PRIMARY TELEPHONY & PIPELINE STATUS CARD ---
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
                StatusRow(
                    label = "Shizuku IPC Bridge",
                    statusText = when {
                        !state.isShizukuAvailable -> "NOT RUNNING"
                        state.isShizukuPermissionGranted -> "CONNECTED (GRANTED)"
                        else -> "PERMISSION REQUIRED"
                    },
                    statusColor = when {
                        !state.isShizukuAvailable -> CsColors.Danger
                        state.isShizukuPermissionGranted -> CsColors.Safe
                        else -> CsColors.Warn
                    }
                )

                // Honest state-aware copy for cellular call hook
                val callHookStatus = when {
                    state.isSimulation -> "SIMULATED SESSION"
                    state.isCallActive && state.isStreamConnected -> "ACTIVE (${state.callNumber})"
                    state.isCallActive -> "CALL DETECTED · AWAITING AUDIO"
                    else -> "INACTIVE"
                }
                StatusRow(
                    label = "Cellular Call Hook",
                    statusText = callHookStatus,
                    statusColor = if (state.isCallActive || state.isSimulation) CsColors.Safe else CsColors.TextSecondary
                )

                StatusRow(
                    label = "Audio Stream Channel",
                    statusText = if (state.isStreamConnected) "CONNECTED (${state.activeCodec})" else "DISCONNECTED",
                    statusColor = if (state.isStreamConnected) CsColors.Accent else CsColors.TextSecondary
                )

                StatusRow(
                    label = "Inference Backend",
                    statusText = if (state.isGeminiEnabled) "GOOGLE GEMINI (CLOUD)" else "WHISPER TINY (OFFLINE)",
                    statusColor = if (state.isGeminiEnabled) CsColors.Accent else CsColors.Warn
                )
            }
        }

        // --- 3. INFERENCE BACKEND CARD (HONEST DEFENSIVE FRAMING) ---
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
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Outlined.CloudQueue, null, tint = CsColors.Accent, modifier = Modifier.size(18.dp))
                        Text(
                            text = "Inference Backend: Google Gemini (Cloud)",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = CsColors.TextPrimary
                        )
                    }
                    CyberBadge(
                        text = if (state.isGeminiEnabled) "READY" else "NO KEY",
                        backgroundColor = if (state.isGeminiEnabled) CsColors.Safe.copy(alpha = 0.12f) else Color(0xFF20222B),
                        textColor = if (state.isGeminiEnabled) CsColors.Safe else CsColors.TextSecondary,
                        borderColor = if (state.isGeminiEnabled) CsColors.Safe.copy(alpha = 0.5f) else CsColors.Outline
                    )
                }

                Text(
                    text = "Multimodal cloud LLM utilized for zero-shot acoustic speech transcription, Indian colloquialisms, and conversational fraud classification.",
                    fontSize = 12.sp,
                    color = CsColors.TextSecondary,
                    lineHeight = 16.sp
                )

                if (state.isGeminiEnabled && !isEditingKey) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF111722), RoundedCornerShape(8.dp))
                                .border(1.dp, CsColors.Outline, RoundedCornerShape(8.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = "GEMINI KEY: ••••••••••••••••",
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = CsColors.Safe
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CyberButton(
                                onClick = { isEditingKey = true },
                                backgroundColor = Color(0xFF172030),
                                borderColor = CsColors.Outline,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp)
                            ) {
                                Text("Change Key", fontSize = 11.sp, color = CsColors.Accent)
                            }
                            Spacer(Modifier.width(8.dp))
                            CyberButton(
                                onClick = onClearNeuralApiKey,
                                backgroundColor = Color(0xFF2C1318),
                                borderColor = CsColors.Danger.copy(alpha = 0.4f),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp)
                            ) {
                                Text("Remove Key", fontSize = 11.sp, color = CsColors.Danger)
                            }
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = apiKeyInput,
                        onValueChange = { apiKeyInput = it },
                        label = { Text("Gemini API Key", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = CsColors.Accent,
                            unfocusedBorderColor = CsColors.Outline,
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedContainerColor = Color(0xFF111722),
                            unfocusedContainerColor = Color(0xFF0F141E)
                        )
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (state.isGeminiEnabled) {
                            CyberButton(
                                onClick = { isEditingKey = false },
                                backgroundColor = Color(0xFF1C1E26),
                                borderColor = CsColors.Outline,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp)
                            ) {
                                Text("Cancel", fontSize = 12.sp, color = CsColors.TextSecondary)
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        CyberButton(
                            onClick = {
                                if (apiKeyInput.isNotBlank()) {
                                    onSaveNeuralApiKey(apiKeyInput.trim())
                                    isEditingKey = false
                                    apiKeyInput = ""
                                }
                            },
                            backgroundColor = CsColors.Accent.copy(alpha = 0.15f),
                            borderColor = CsColors.Accent,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            Text("Save Key", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = CsColors.Accent)
                        }
                    }
                }
            }
        }

        // --- 4. SYSTEM & DIAGNOSTICS CARD ---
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
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Outlined.Build, null, tint = CsColors.TextSecondary, modifier = Modifier.size(16.dp))
                        Text(
                            text = "Telephony Permissions & Telemetry",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = CsColors.TextSecondary
                        )
                    }

                    CyberButton(
                        onClick = { isDiagnosticsExpanded = !isDiagnosticsExpanded },
                        backgroundColor = Color(0xFF181B26),
                        borderColor = CsColors.Outline,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = if (isDiagnosticsExpanded) "Hide" else "Show",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = CsColors.Accent
                        )
                    }
                }

                if (isDiagnosticsExpanded) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!state.isShizukuPermissionGranted) {
                            CyberButton(
                                onClick = onRequestShizukuPermission,
                                modifier = Modifier.fillMaxWidth(),
                                backgroundColor = Color(0xFF142B38),
                                borderColor = CsColors.Accent.copy(alpha = 0.6f)
                            ) {
                                Text("Request Shizuku Permission", fontWeight = FontWeight.Bold, color = CsColors.Accent)
                            }
                        }

                        CyberButton(
                            onClick = onGrantAppOps,
                            modifier = Modifier.fillMaxWidth(),
                            backgroundColor = Color(0xFF1A1F2D),
                            borderColor = CsColors.Outline
                        ) {
                            Text("Grant Telecom Call AppOp via Shizuku", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = CsColors.Accent)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CyberButton(
                                onClick = onStartManualCapture,
                                modifier = Modifier.weight(1f),
                                backgroundColor = Color(0xFF112C1E),
                                borderColor = Color(0xFF1B5E3C)
                            ) {
                                Text("Test Start Stream", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = CsColors.Safe)
                            }
                            CyberButton(
                                onClick = onStopManualCapture,
                                modifier = Modifier.weight(1f),
                                backgroundColor = Color(0xFF321316),
                                borderColor = CsColors.Danger.copy(alpha = 0.4f)
                            ) {
                                Text("Test Stop Stream", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = CsColors.Danger)
                            }
                        }

                        // Stream Telemetry
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF0F1118), RoundedCornerShape(8.dp))
                                .border(1.dp, CsColors.Outline, RoundedCornerShape(8.dp))
                                .padding(10.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = "STREAM TELEMETRY:",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    color = CsColors.TextSecondary
                                )
                                Text(
                                    text = "Packets: ${state.totalPacketsReceived} | Bytes: ${state.totalBytesReceived} | Codec: ${state.activeCodec}",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    color = CsColors.TextPrimary
                                )
                                if (state.lastPacket != null) {
                                    val p = state.lastPacket
                                    Text(
                                        text = "Last: #${p.sequenceNumber} · ${p.sizeBytes}B · delta: ${p.deltaMs}ms",
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 10.sp,
                                        color = CsColors.Accent
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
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
    Text(
        text = text,
        color = color,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .border(1.dp, color.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
            .background(color.copy(alpha = 0.08f), RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp)
    )
}

@Composable
fun TranscriptLineItem(line: TranscriptEntry) {
    val isCaller = line.speaker == Speaker.CALLER
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isCaller) Alignment.Start else Alignment.End
    ) {
        Text(
            text = "${if (isCaller) "Caller" else "You"} · ${line.timestampFormatted}",
            color = CsColors.TextSecondary,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )
        Spacer(Modifier.height(4.dp))
        Box(
            modifier = Modifier
                .widthIn(max = 300.dp)
                .background(
                    if (isCaller) CsColors.Danger.copy(alpha = 0.10f) else Color(0xFF1B2230),
                    RoundedCornerShape(12.dp)
                )
                .border(
                    1.dp,
                    if (isCaller) CsColors.Danger.copy(alpha = 0.35f) else CsColors.Outline,
                    RoundedCornerShape(12.dp)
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
            .background(Color(0xFF10131B), RoundedCornerShape(10.dp))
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
            .background(Color(0xFF121620))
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
                        background = Color(0xFF382312),
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFFFB74D)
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
