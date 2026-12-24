@file:OptIn(ExperimentalLayoutApi::class)

package com.example.scamcallmonitor

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.view.View
import android.view.WindowManager.LayoutParams.FLAG_SECURE
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.content.edit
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.scamcallmonitor.detection.check.ActionPolicy
import com.example.scamcallmonitor.detection.check.Effect
import com.example.scamcallmonitor.detection.check.Source
import com.example.scamcallmonitor.ui.help.HelpEntry
import com.example.scamcallmonitor.ui.help.callHelp
import com.example.scamcallmonitor.ui.settings.refreshCallAccess
import com.example.scamcallmonitor.ui.help.HelpNow
import com.example.scamcallmonitor.ui.help.CheckInDialog
import com.example.scamcallmonitor.ui.help.CheckInStrings
import com.example.scamcallmonitor.ui.help.openChooser
import com.example.scamcallmonitor.ui.awareness.TipsScreen
import com.example.scamcallmonitor.ui.practice.PracticeEntry
import com.example.scamcallmonitor.ui.practice.PracticeScreen
import com.example.scamcallmonitor.history.LocalHistory
import com.example.scamcallmonitor.ui.history.HistoryScreen
import com.example.scamcallmonitor.ui.history.SummaryCard
import com.example.scamcallmonitor.ui.history.SummaryStrings
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.example.scamcallmonitor.state.*
import com.example.scamcallmonitor.ui.*

class MainActivity : ComponentActivity() {
    private lateinit var monitor: TestMonitor
    private var launchRevision by mutableIntStateOf(0)
    private var openHelp = false
    private var foreground by mutableStateOf(false)
    private var incoming by mutableStateOf<SharedInput?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        if (android.os.Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(false)
        window.addFlags(FLAG_SECURE)
        // The checker has no login fields. Exclude private drafts from autofill and content capture.
        window.decorView.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        window.decorView.importantForContentCapture = View.IMPORTANT_FOR_CONTENT_CAPTURE_NO_EXCLUDE_DESCENDANTS
        AppLanguageState.init(this)
        val prefs = getSharedPreferences("test_monitor", MODE_PRIVATE)
        monitor = TestMonitor(
            PhoneStateSource(applicationContext),
            optedIn = prefs.getInt("consented_version", -1) == BuildConfig.VERSION_CODE,
            persist = { enabled ->
                prefs.edit { putInt("consented_version", if (enabled) BuildConfig.VERSION_CODE else -1) }
            }
        )
        launchRevision = savedInstanceState?.getInt(LAUNCH_REVISION) ?: 0
        handleLaunch(intent, fresh = savedInstanceState == null)
        setContent {
            SaffronTheme {
                key(launchRevision) {
                    CyberSentinelApp(monitor, openHelp, incoming) { incoming = null }
                    // System pickers can be translucent and own the task snapshot.
                    if (!foreground) Box(Modifier.fillMaxSize().background(CsColors.Bg))
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        // Preserve the non-sensitive Compose group key so interrupted pickers can show a retry.
        outState.putInt(LAUNCH_REVISION, launchRevision)
        super.onSaveInstanceState(outState)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleLaunch(intent, fresh = true)
    }

    private fun handleLaunch(request: Intent, fresh: Boolean) {
        val share = request.action == Intent.ACTION_SEND || request.action == Intent.ACTION_SEND_MULTIPLE
        if (!share && request.action != HELP_NOW) return
        // Never re-read an old share after process restoration or a launch from Recents.
        if (request === intent) setIntent(Intent.makeMainActivity(componentName))
        if (!fresh || request.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        monitor.demo.stop()
        openHelp = !share
        incoming = if (share) SharedInput.from(request) else null
        launchRevision++
    }

    override fun onResume() {
        super.onResume()
        foreground = true
        refreshCallAccess()
        monitor.resume()
    }

    override fun onPause() {
        foreground = false
        monitor.pause()
        super.onPause()
    }

    private companion object {
        const val LAUNCH_REVISION = "launch_revision"
        const val HELP_NOW = "com.example.scamcallmonitor.HELP_NOW"
    }
}

@Composable
internal fun CyberSentinelApp(
    monitor: TestMonitor,
    openHelp: Boolean = false,
    share: SharedInput? = null,
    history: LocalHistory = ScamCallApplication.instance.history,
    launchChooser: ((Intent) -> Boolean)? = null,
    onConsumed: () -> Unit = {}
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val preview = rememberCallPreview()
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    // Home can show both private drafts and the latest saved check. Protect it and Call logs
    // before the first frame, including while Android transitions to the lock screen.
    val window = LocalActivity.current?.window
    val privateTab = selectedTab <= 1 || preview?.showOnHome == true
    DisposableEffect(window, privateTab) {
        if (privateTab || android.os.Build.VERSION.SDK_INT < 33) window?.addFlags(FLAG_SECURE)
        else window?.clearFlags(FLAG_SECURE)
        onDispose { window?.addFlags(FLAG_SECURE) }
    }
    var duringCall by rememberSaveable { mutableStateOf(false) }
    var helpOpen by rememberSaveable { mutableStateOf(openHelp) }
    var practiceOpen by remember { mutableStateOf(false) }
    var checkInId by remember { mutableStateOf<String?>(null) }
    fun openCheckIn() {
        if (selectedTab == 0 && !monitor.demo.state.value.isSimulation && checkInId == null) {
            checkInId = java.util.UUID.randomUUID().toString()
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { checkInId = null }
    fun openPractice() {
        monitor.demo.stop()
        selectedTab = 2
        practiceOpen = true
    }
    val demo by monitor.demo.state.collectAsState()
    val busy by monitor.demo.callBusy.collectAsState()
    if (preview != null) {
        val status by monitor.status.collectAsState()
        var previous by remember { mutableStateOf(status) }
        LaunchedEffect(status, busy) {
            // The optional foreground observer can only interrupt an exercise, never launch one.
            if (busy || (previous == TestStatus.NO_VERIFIED_AUDIO && previous != status) ||
                (previous != TestStatus.OFF && status == TestStatus.OFF)) preview.stop()
            previous = status
        }
    }
    val historyState by history.state.collectAsState()
    val scope = rememberCoroutineScope()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { scope.launch { history.refresh() } }
    LaunchedEffect(historyState.records) {
        val expiry = historyState.records.minOfOrNull { it.expiresAt } ?: return@LaunchedEffect
        delay((expiry - System.currentTimeMillis()).coerceAtLeast(0))
        history.refresh()
    }
    val focus = androidx.compose.ui.platform.LocalFocusManager.current

    Scaffold(
        containerColor = CsColors.Bg,
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = {
            CyberBottomBar(
                selectedTab = selectedTab,
                onTabSelected = {
                    if (it != 0) monitor.demo.stop()
                    if (it != 0 && it != 3) preview?.stop()
                    practiceOpen = false
                    selectedTab = it
                },
                modifier = Modifier.navigationBarsPadding()
            )
        }
    ) { innerPadding ->
        Box(Modifier.fillMaxSize().padding(innerPadding)) {
            when (selectedTab) {
                0 -> if (preview?.showOnHome == true) {
                    preview.Home(onHelp = { preview.stop(); helpOpen = true })
                } else LiveDefenseScreen(
                    state = demo, history = history, player = monitor.demo,
                    share = share, onConsumed = onConsumed,
                    onPractice = ::openPractice,
                    onCheckIn = ::openCheckIn,
                    onOpenHistory = {
                        monitor.demo.stop()
                        selectedTab = 1
                    },
                    onCallHelp = {
                        focus.clearFocus()
                        duringCall = true
                        helpOpen = true
                    },
                    onHelp = {
                        focus.clearFocus()
                        monitor.demo.stop()
                        helpOpen = true
                    }
                )
                1 -> HistoryScreen(history) { preview?.History() }
                2 -> if (practiceOpen) PracticeScreen { practiceOpen = false } else TipsScreen(::openPractice)
                3 -> com.example.scamcallmonitor.ui.settings.SettingsScreen(monitor) {
                    if (!busy) preview?.Setup { monitor.demo.stop(); selectedTab = 0 }
                }
            }
        }
    }
    if (helpOpen) {
        val helpId = remember { java.util.UUID.randomUUID().toString() }
        var activeId by remember { mutableStateOf<String?>(helpId) }
        DisposableEffect(helpId) { onDispose { activeId = null } }
        HelpNow(duringCall = duringCall, onClose = { activeId = null; helpOpen = false; duringCall = false }, onCheckIn = ::openCheckIn, open = { destination ->
            // The only entry here is the tap on the named destination in manual Help.
            ActionPolicy.allows(Effect.OPEN_HELP_DESTINATION, Source.MANUAL, helpId, activeId,
                userGesture = true, consent = helpOpen && !monitor.demo.state.value.isSimulation) &&
                destination.open(context)
        })
    }
    checkInId?.let { id ->
        val copy = CheckInStrings(LocalStrings.current)
        key(id) {
            DisposableEffect(Unit) { onDispose { if (checkInId == id) checkInId = null } }
            CheckInDialog(close = { checkInId = null }) { draft ->
                val allowed = ActionPolicy.allows(Effect.SHARE_CHECK_IN, Source.MANUAL, id, checkInId,
                    userGesture = true, consent = selectedTab == 0 && !monitor.demo.state.value.isSimulation)
                if (!allowed) return@CheckInDialog false
                val intent = draft.chooser(context, copy)
                val opened = launchChooser?.invoke(intent) ?: context.openChooser(intent)
                // A chooser launch says nothing about delivery. Discard edits even if the user cancels there.
                if (opened) checkInId = null
                opened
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
internal fun LiveDefenseScreen(
    state: UiMonitorState,
    history: LocalHistory,
    player: DemoPlayer,
    onHelp: () -> Unit,
    onCallHelp: () -> Unit,
    share: SharedInput?,
    onConsumed: () -> Unit,
    onPractice: () -> Unit,
    onCheckIn: () -> Unit,
    onOpenHistory: () -> Unit = {}
) {
    val s = LocalStrings.current
    val scope = rememberCoroutineScope()
    val scripts = remember(s) { DemoScripts(s) }
    var demosExpanded by rememberSaveable { mutableStateOf(false) }
    val scroll = rememberScrollState()
    LaunchedEffect(state.isSimulation) {
        if (state.isSimulation) {
            demosExpanded = false
            scroll.scrollTo(0)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(scroll),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Allow the language switch to wrap on narrow screens.
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.heightIn(min = 54.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Outlined.Shield, contentDescription = null, tint = CsColors.Accent, modifier = Modifier.size(22.dp))
                Text("CyberSentinel", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = CsColors.TextPrimary)
            }
            LanguageSwitch()
        }

        // --- 1b. STATUS HERO: one word the user can read at a glance ---
        val largeText = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.5f
        val (statusWord, statusSub, statusColor) = when {
            state.isSimulation -> Triple(s.statusDemo, s.demoSubtitle, CsColors.Warn)
            else -> Triple(s.statusIdle, s.statusSubIdle, CsColors.Accent)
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
                fontSize = if (largeText) 32.sp else 52.sp,
                lineHeight = if (largeText) 38.sp else 62.sp,
                fontWeight = FontWeight.ExtraBold,
                color = statusColor
            )
            if (!largeText && !state.isSimulation) {
                Text(text = statusSub, fontSize = 15.sp, lineHeight = 21.sp, color = CsColors.TextSecondary)
            }
        }

        HelpEntry(onHelp)

        if (state.isSimulation) {
            DemoConversation(state, player, scripts)
            return@Column
        }

        OutlinedButton(onClick = onCallHelp, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Icon(Icons.Outlined.PhoneInTalk, null)
            Spacer(Modifier.width(8.dp))
            Text(s.callHelp.title)
        }

        ScamCheckCard(onHelp = onHelp, share = share, onConsumed = onConsumed,
            onCheckIn = onCheckIn, history = history)
        val saved by history.state.collectAsState()
        saved.rows.firstOrNull()?.let { recent ->
            Text(remember(s) { SummaryStrings(s) }.title, fontWeight = FontWeight.SemiBold, color = CsColors.TextSecondary)
            SummaryCard(recent, onOpenHistory)
        }

        val busy by player.callBusy.collectAsState()
        PracticeEntry(onPractice)
        if (!busy) {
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
                        fun start(scenario: DemoScenario) {
                            player.startSimulationScenario(scenario, scripts.lines(scenario), scope)
                        }
                        CyberScenarioButton(Icons.Outlined.LocalShipping, s.demoCourierTitle, s.demoCourierSub, CsColors.Accent) {
                            start(DemoScenario.COURIER)
                        }
                        CyberScenarioButton(Icons.Outlined.AccountBalance, s.demoKycTitle, s.demoKycSub, CsColors.Warn) {
                            start(DemoScenario.BANK)
                        }
                        CyberScenarioButton(Icons.Outlined.Gavel, s.demoArrestTitle, s.demoArrestSub, CsColors.Danger) {
                            start(DemoScenario.POLICE)
                        }
                        CyberScenarioButton(Icons.Outlined.Info, scripts.advice, scripts.adviceSub, CsColors.Accent) {
                            start(DemoScenario.ADVICE)
                        }
                    } // if (demosExpanded)
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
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
