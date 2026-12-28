@file:OptIn(ExperimentalLayoutApi::class)

package com.example.scamcallmonitor

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.scamcallmonitor.detection.check.ActionPolicy
import com.example.scamcallmonitor.detection.check.Effect
import com.example.scamcallmonitor.detection.check.Exposure
import com.example.scamcallmonitor.detection.check.Source
import com.example.scamcallmonitor.history.LocalHistory
import com.example.scamcallmonitor.state.*
import com.example.scamcallmonitor.ui.*
import com.example.scamcallmonitor.ui.awareness.TipsScreen
import com.example.scamcallmonitor.ui.help.CheckInDialog
import com.example.scamcallmonitor.ui.help.CheckInStrings
import com.example.scamcallmonitor.ui.help.HelpEntry
import com.example.scamcallmonitor.ui.help.HelpNow
import com.example.scamcallmonitor.ui.help.callHelp
import com.example.scamcallmonitor.ui.help.openChooser
import com.example.scamcallmonitor.ui.history.HistoryScreen
import com.example.scamcallmonitor.ui.history.SummaryCard
import com.example.scamcallmonitor.ui.practice.PracticeEntry
import com.example.scamcallmonitor.ui.practice.PracticeStrings
import com.example.scamcallmonitor.ui.practice.PracticeScreen
import com.example.scamcallmonitor.ui.settings.refreshCallAccess
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private lateinit var monitor: TestMonitor
    private var launchRevision by mutableIntStateOf(0)
    private var openHelp = false
    private var foreground by mutableStateOf(false)
    private var incoming by mutableStateOf<SharedInput?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        // The opaque app background and theme-aware icons supply contrast on three-button devices.
        window.isNavigationBarContrastEnforced = false
        super.onCreate(savedInstanceState)
        protectPrivateWindow()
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
                    // A shortcut or incoming share must always take the direct path, even after rotation.
                    if (launchRevision == 0) {
                        FirstLaunch(access = { com.example.scamcallmonitor.ui.settings.TourAccess(monitor) }) {
                            CyberSentinelApp(monitor)
                        }
                    } else CyberSentinelApp(monitor, openHelp, incoming) { incoming = null }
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
    var duringCall by rememberSaveable { mutableStateOf(false) }
    var recovery by remember { mutableStateOf(emptySet<Exposure>()) }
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

    // Child screens register their own back handlers after this root fallback.
    androidx.activity.compose.BackHandler(enabled = selectedTab != 0 && !practiceOpen) {
        preview?.stop()
        selectedTab = 0
    }

    val wide = androidx.compose.ui.platform.LocalWindowInfo.current.containerDpSize.width >= 600.dp
    val selectTab: (Int) -> Unit = {
        if (it != 0) monitor.demo.stop()
        if (it != 0 && it != 3) preview?.stop()
        practiceOpen = false
        selectedTab = it
    }
    Scaffold(
        modifier = Modifier.sentinelBackdrop(selectedTab),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = { if (!wide) CyberBottomBar(selectedTab, selectTab) }
    ) { innerPadding ->
        Row(Modifier.fillMaxSize().padding(innerPadding).consumeWindowInsets(innerPadding)) {
            if (wide) CyberRail(selectedTab, selectTab)
            Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                Box(Modifier.widthIn(max = 640.dp).fillMaxSize()) {
                    when (selectedTab) {
                        0 -> if (preview?.showOnHome == true) {
                            preview.Home(onHelp = { preview.stop(); helpOpen = true })
                        } else LiveDefenseScreen(
                            state = demo, history = history, player = monitor.demo,
                            share = share, onConsumed = onConsumed,
                            onPractice = ::openPractice,
                            onCheckIn = ::openCheckIn,
                            onCallSetup = { selectTab(3) },
                            onOpenHistory = {
                                monitor.demo.stop()
                                selectedTab = 1
                            },
                            onRecovery = { choices ->
                                focus.clearFocus()
                                monitor.demo.stop()
                                recovery = choices
                                helpOpen = true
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
                        1 -> HistoryScreen(history, onNewCheck = { selectedTab = 0 }) { preview?.History() }
                        2 -> if (practiceOpen) PracticeScreen { practiceOpen = false } else TipsScreen(::openPractice)
                        3 -> com.example.scamcallmonitor.ui.settings.SettingsScreen(monitor) {
                            if (!busy) preview?.Setup { monitor.demo.stop(); selectedTab = 0 }
                        }
                    }
                    // Ease the scroll boundary into the floating navigation dock.
                    if (!wide) Spacer(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(8.dp)
                        .background(Brush.verticalGradient(listOf(CsColors.Bg.copy(0f), CsColors.Bg))))
                }
            }
        }
    }
    if (helpOpen) {
        val helpId = remember { java.util.UUID.randomUUID().toString() }
        var activeId by remember { mutableStateOf<String?>(helpId) }
        DisposableEffect(helpId) { onDispose { activeId = null } }
        HelpNow(duringCall = duringCall, initialRecovery = recovery, onClose = {
            activeId = null
            helpOpen = false
            recovery = emptySet()
            duringCall = false
        }, onCheckIn = ::openCheckIn, open = { destination ->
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

@Composable
private fun HomeHeader(onHelp: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val small = maxWidth < 360.dp || LocalDensity.current.fontScale > 1.05f ||
            LocalStrings.current == AppStrings.HINGLISH
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(27.dp), contentAlignment = Alignment.Center) {
                    Image(painterResource(R.drawable.sentinel_crystal), null, Modifier.requiredSize(32.dp))
                }
                Text("CyberSentinel", style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold, fontSize = if (small) 18.sp else 20.sp, letterSpacing = (-0.75).sp)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LanguageSwitch(compact = true, iconOnly = true)
                HelpEntry(compact = small, onClick = onHelp)
            }
        }
    }
}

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
    onCallSetup: () -> Unit,
    onRecovery: (Set<Exposure>) -> Unit = {},
    onOpenHistory: () -> Unit = {}
) {
    val s = LocalStrings.current
    val scope = rememberCoroutineScope()
    val scripts = remember(s) { DemoScripts(s) }
    var demosExpanded by rememberSaveable { mutableStateOf(false) }
    val scroll = rememberScrollState()
    LaunchedEffect(state.isSimulation) {
        if (state.isSimulation) demosExpanded = false
        scroll.scrollTo(0)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scroll)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        HomeHeader(onHelp)
        if (state.isSimulation) {
            Text(s.statusDemo, style = MaterialTheme.typography.titleLarge, color = CsColors.Warn)
            DemoConversation(state, player, scripts)
            return@Column
        }

        ScamCheckCard(
            intro = { ProtectionDashboard(onCallSetup) },
            onReset = { scope.launch { scroll.scrollTo(0) } },
            onHelp = onHelp, onRecovery = onRecovery,
            share = share, onConsumed = onConsumed, onCheckIn = onCheckIn, history = history,
            duringCall = onCallHelp,
            shortcuts = {
                val busy by player.callBusy.collectAsState()
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val stack = maxWidth < 310.dp || LocalDensity.current.fontScale > 1.1f
                    Column(verticalArrangement = Arrangement.spacedBy(if (stack) 4.dp else 10.dp)) {
                        if (stack) {
                            Text(s.localized("Quick access", "त्वरित विकल्प", "झटपट पर्याय", "Quick access"),
                                Modifier.padding(start = 4.dp, bottom = 8.dp), style = MaterialTheme.typography.titleLarge)
                            val count = if (busy) 2 else 3
                            ActionRow(s.callHelp.title, Icons.Outlined.PhoneInTalk, CsColors.Safe,
                                index = 0, count = count, onClick = onCallHelp)
                            PracticeEntry(onPractice, index = 1, count = count)
                        } else {
                            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                QuickAction(s.callHelp.title, Icons.Outlined.PhoneInTalk, CsColors.Safe, onCallHelp)
                                QuickAction(PracticeStrings(s).title, Icons.Outlined.School, CsColors.Accent, onPractice)
                            }
                        }
                        if (!busy) {
                            DemoMenu(demosExpanded, { demosExpanded = it }, scripts, grouped = stack) { scenario ->
                                player.startSimulationScenario(scenario, scripts.lines(scenario), scope)
                            }
                        }
                    }
                }
                val saved by history.state.collectAsState()
                saved.rows.firstOrNull()?.let { recent ->
                    Text(s.localized("Latest saved check", "आखिरी सहेजी गई जाँच", "शेवटची जतन केलेली तपासणी", "Aakhri saved check"), fontWeight = FontWeight.SemiBold, color = CsColors.TextSecondary)
                    SummaryCard(recent, onOpenHistory)
                }

            }
        )
        Spacer(Modifier.height(8.dp))
    }
}
