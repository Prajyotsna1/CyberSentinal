package com.example.scamcallmonitor.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.os.Build
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.scamcallmonitor.SharedInput
import com.example.scamcallmonitor.detection.*
import com.example.scamcallmonitor.detection.check.*
import com.example.scamcallmonitor.history.CheckSummary
import com.example.scamcallmonitor.history.InvestmentReview
import com.example.scamcallmonitor.history.LocalHistory
import com.example.scamcallmonitor.media.*
import com.example.scamcallmonitor.ui.help.CheckInStrings
import com.example.scamcallmonitor.ui.help.help
import com.example.scamcallmonitor.ui.help.callHelp
import com.example.scamcallmonitor.ui.history.ReviewSummary
import com.example.scamcallmonitor.ui.history.SummaryStrings
import kotlinx.coroutines.*

@Composable
internal fun ScamCheckCard(
    modifier: Modifier = Modifier,
    intro: (@Composable () -> Unit)? = null,
    shortcuts: (@Composable () -> Unit)? = null,
    onReset: () -> Unit = {},
    duringCall: (() -> Unit)? = null,
    onHelp: (() -> Unit)? = null,
    onRecovery: ((Set<Exposure>) -> Unit)? = null,
    onCheckIn: (() -> Unit)? = null,
    share: SharedInput? = null,
    onConsumed: () -> Unit = {},
    history: LocalHistory? = null,
    openImage: ((android.net.Uri) -> java.io.InputStream?)? = null
) {
    val s = LocalStrings.current
    val scope = rememberCoroutineScope()
    val session = remember { CheckSession(SystemClock::elapsedRealtime) }
    val state by session.state.collectAsState()
    var previousId by remember { mutableStateOf(state.id) }
    LaunchedEffect(state.id) {
        if (previousId != state.id) onReset()
        previousId = state.id
    }
    val context = LocalContext.current
    val resolver = context.contentResolver
    var importedAt by remember { mutableStateOf<Pair<String, Long>?>(null) }
    val focus = LocalFocusManager.current

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { session.expire() }
    LaunchedEffect(state.id, state.lastActive) {
        delay((state.lastActive + CheckSession.IDLE_MS - SystemClock.elapsedRealtime()).coerceAtLeast(0))
        session.expire()
    }
    DisposableEffect(session) { onDispose { session.clear() } }

    fun check(input: String, source: Source, error: Limitation? = null) {
        val ticket = session.begin(source) ?: return
        val id = ticket.itemId
        if (error != null) {
            session.finish(ticket, Evidence(id, source, limitation = error))
        } else {
            scope.launch {
                val item = withContext(Dispatchers.Default) {
                    try {
                        EvidenceReader.message(input, id, source, ticket.atMs)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: RuntimeException) {
                        Evidence(id, source, limitation = Limitation.UNSUPPORTED)
                    }
                }
                session.finish(ticket, item)
            }
        }
    }

    LaunchedEffect(share) {
        if (share != null) {
            check(share.text.orEmpty(), Source.SHARED, share.limitation)
            onConsumed()
        }
    }

    // Restore only an interruption flag. A URI, draft or in-flight ticket must never be replayed.
    var pendingImage by rememberSaveable { mutableStateOf(false) }
    var returnToPicker by remember(state.id) { mutableStateOf(false) }
    var picking by remember(state.id) { mutableStateOf<Ticket?>(null) }
    var requestedLanguage by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        if (pendingImage && picking == null) {
            pendingImage = false
            if (share == null && state.items.isEmpty()) check("", Source.QR, Limitation.INTERRUPTED)
        }
    }
    LaunchedEffect(state.running) {
        if (state.running == null) pendingImage = false
    }
    fun finishQr(ticket: Ticket, request: UpiRequest?) {
        pendingImage = false
        session.finish(ticket, EvidenceReader.payment(ticket.itemId, Source.QR, ticket.atMs, request))
    }
    val chooseQr = key(state.id) {
        rememberLauncherForActivityResult(QrPicker) { selection ->
            val ticket = picking?.takeIf { it.source == Source.QR } ?: return@rememberLauncherForActivityResult
            picking = null
            if (!session.accepts(ticket)) {
                pendingImage = false
            } else if (selection == null) {
                pendingImage = false
                // Drop only this ticket. Keep the link editor and its original evidence.
                session.edit()
                returnToPicker = true
            } else {
                scope.launch {
                    val request = withContext(Dispatchers.IO) {
                        selection.read(openImage ?: resolver::openInputStream)
                    }
                    if (session.accepts(ticket)) finishQr(ticket, request)
                }
            }
        }
    }

    androidx.activity.compose.BackHandler(enabled = state.items.isNotEmpty() && picking == null) {
        focus.clearFocus()
        if (state.adding) session.cancel() else session.clear()
    }

    val media = key(state.id) {
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { response ->
            val ticket = picking?.takeIf { it.source == Source.OCR || it.source == Source.RECORDING } ?: return@rememberLauncherForActivityResult
            picking = null
            pendingImage = false
            if (!session.accepts(ticket)) return@rememberLauncherForActivityResult
            if (response.resultCode == Activity.RESULT_CANCELED) {
                session.edit()
            } else {
                val audio = ticket.source == Source.RECORDING
                val item = when (response.resultCode) {
                    Activity.RESULT_OK -> MediaText.evidence(ticket, response.data?.getIntArrayExtra(MediaActivity.FACTS),
                        response.data?.getLongExtra(MediaActivity.AMOUNT, 0),
                        response.data?.getBooleanExtra(MediaActivity.AUDIO_GAP, false) == true,
                        response.data?.getIntArrayExtra(MediaActivity.RECOVERY))
                    else -> Evidence(ticket.itemId, ticket.source, limitation = when (response.resultCode) {
                        MediaActivity.MISSING -> if (audio) Limitation.MISSING_SPEECH else Limitation.MISSING_PACK
                        MediaActivity.INTERRUPTED -> Limitation.INTERRUPTED
                        else -> if (audio) Limitation.AUDIO else Limitation.SCREENSHOT
                    })
                }
                session.finish(ticket, item)
            }
        }
    }
    Column(modifier.fillMaxWidth().semantics { isTraversalGroup = true },
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val newCheck = state.items.isEmpty()
        if (newCheck) intro?.invoke()
        val title = when {
            newCheck -> s.checkTitle
            state.adding -> s.check.add
            else -> s.localized("Check result", "जाँच का नतीजा", "तपासणीचा निकाल", "Check ka result")
        }
        val labels = state.items.map { s.origin(it) }
        val sources = labels.mapIndexed { index, label ->
            if (labels.count { it == label } > 1) "$label ${index + 1}" else label
        }
        if (newCheck || state.adding) {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f).semantics { heading() },
                    style = MaterialTheme.typography.headlineSmall, color = CsColors.TextPrimary)
                InputHelp()
            }
        }
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!newCheck) {
                FlowRow(Modifier.fillMaxWidth().padding(start = 4.dp), horizontalArrangement = Arrangement.SpaceBetween,
                    itemVerticalAlignment = Alignment.CenterVertically, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (!state.adding) Text(title, Modifier.padding(end = 8.dp).semantics { heading() },
                        style = MaterialTheme.typography.titleMedium, color = CsColors.TextPrimary)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Outlined.Description, null, Modifier.size(18.dp), tint = CsColors.TextSecondary)
                        Text(sources.joinToString("  +  "), style = MaterialTheme.typography.bodyMedium,
                            color = CsColors.TextSecondary)
                    }
                }
                if (!state.adding) state.payment?.let { PaymentReview(it, state.intent, session::select) }
                state.items.forEach { item ->
                    item.reportedPaise?.let {
                        Text(MediaStrings(s).amount + " · ₹" + java.math.BigDecimal.valueOf(it, 2).toPlainString(),
                            color = CsColors.TextSecondary)
                    }
                }
                DecisionPanel(state, sources)
                if (!state.adding && state.recovery.isNotEmpty() && onRecovery != null) {
                    CheckButton(s.openRecovery) {
                        if (!session.expire() && state == session.state.value) onRecovery(state.recovery)
                    }
                }
                if (!state.adding) ObservedCues(state, sources)
            }
            val candidate = state.proposed
            when {
                // Keep the initiating control in the accessibility tree until the picker returns.
                state.running != null && picking == null -> LinearProgressIndicator(Modifier.fillMaxWidth(), color = CsColors.Accent)
                candidate != null -> {
                    val limit = candidate.limitation
                    if (limit != null) {
                        Text(s.limitation(limit), color = CsColors.Warn)
                    } else {
                        Text(s.check.prompt, fontWeight = FontWeight.Bold, color = CsColors.TextPrimary)
                        Text(s.origin(candidate), color = CsColors.TextSecondary)
                        candidate.paymentIssue?.let { Text(s.limitation(it), color = CsColors.Warn) }
                        candidate.payment?.let { PaymentDetails(it) }
                        CheckButton(s.check.confirm, session::confirm)
                    }
                }
                state.items.isEmpty() || state.adding -> key(state.id, state.adding) {
                    if (importedAt == (state.id to state.revision)) {
                        Text(MediaStrings(s).installed, Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            color = CsColors.Accent)
                    }
                    CheckInput(
                        bringEditorIntoView = state.adding,
                        restorePicker = returnToPicker,
                        onRestored = { returnToPicker = false },
                        onEdit = session::edit,
                        onCheck = { input, error ->
                            focus.clearFocus()
                            check(input, Source.TEXT, error)
                        },
                        onMedia = { language ->
                            requestedLanguage = language
                            focus.clearFocus()
                            val ticket = session.begin(if (language == null) Source.OCR else Source.RECORDING)
                            if (ticket != null) {
                                picking = ticket
                                pendingImage = true
                                media.launch(MediaActivity.intent(context, false, language = language))
                            }
                        },
                        onChoose = {
                            focus.clearFocus()
                            val ticket = session.begin(Source.QR)
                            if (ticket != null) {
                                picking = ticket
                                pendingImage = true
                                try {
                                    chooseQr.launch(Unit)
                                } catch (error: RuntimeException) {
                                    if (error !is ActivityNotFoundException && error !is SecurityException) throw error
                                    picking = null
                                    finishQr(ticket, null)
                                }
                            }
                        }
                    )
                }
            }
            val failedItem = candidate ?: state.items.singleOrNull()
            val failure = failedItem?.limitation
            if (failure == Limitation.MISSING_PACK || failure == Limitation.MISSING_SPEECH) {
                // Set up the missing reader without abandoning a linked check or reopening any file.
                key(failedItem.id) {
                    PackControl(audio = failure == Limitation.MISSING_SPEECH, requestedLanguage = requestedLanguage, onImported = {
                        val active = session.state.value
                        if (!session.expire() && (active.proposed ?: active.items.singleOrNull()) == failedItem) {
                            if (active.adding) session.edit() else session.clear()
                            importedAt = session.state.value.run { id to revision }
                        }
                    })
                }
            }
            if (state.adding) {
                if (failure != null) {
                    CheckButton(SummaryStrings(s).retry, session::edit)
                }
                TextButton(onClick = { pendingImage = false; session.cancel() }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(s.cancel) }
            }
            if (state.items.isNotEmpty()) {
                if (onHelp != null) {
                    GlowButton(if (intro == null) s.help.title else s.help.subtitle,
                        onHelp, icon = Icons.Outlined.Support)
                }
                if (!state.adding) {
                    val canReview = history != null && state.decision.level != Level.UNABLE
                    val actions = listOf(duringCall != null, onCheckIn != null, canReview).count { it }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (duringCall != null) {
                            ActionRow(s.callHelp.title, Icons.Outlined.PhoneInTalk, CsColors.CatOtpDuringCall,
                                compact = true, index = 0, count = actions, onClick = duringCall)
                        }
                        if (onCheckIn != null) {
                            ActionRow(remember(s) { CheckInStrings(s) }.title, Icons.Outlined.People, CsColors.Safe,
                                compact = true, index = if (duringCall == null) 0 else 1, count = actions, onClick = onCheckIn)
                        }
                        if (history != null && canReview) {
                            var saved by remember(state.id, state.revision) { mutableStateOf(false) }
                            var review by remember(state.id, state.revision) { mutableStateOf<CheckSummary?>(null) }
                            val copy = remember(s) { SummaryStrings(s) }
                            if (state.items.any { item -> item.facts.any { it.kind in InvestmentReview.stages } } &&
                                state.items.none { item -> item.audioGap || item.facts.any { it.kind == Kind.PROTECTIVE } }) {
                                Text(copy.compareLater, color = CsColors.TextSecondary, fontSize = 14.sp)
                            }
                            ActionRow(copy.review, Icons.Outlined.BookmarkBorder, CsColors.CatBankKyc, compact = true, index = actions - 1, count = actions) {
                                if (!session.expire()) review = CheckSummary.fromCheck(state)
                            }
                            if (saved) Text(copy.saved, Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                                color = CsColors.Accent)
                            review?.let { draft ->
                                ReviewSummary(draft, state.payment?.paise, { review = null }) { selection ->
                                    val active = session.state.value
                                    !session.expire() && active.revision == state.revision &&
                                        ActionPolicy.allows(Effect.SAVE_SUMMARY, state.items.first().source,
                                            selection.id.toString(), active.id, userGesture = true, consent = review != null,
                                            reviewedMedia = state.items.first().reviewedMedia) &&
                                        history.save(selection).also { saved = it }
                                }
                            }
                        }
                    }
                    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        if (state.items.size == 2) {
                            CheckTextButton(session::undo) { Text(s.check.undo) }
                        } else if (state.decision.level != Level.UNABLE) {
                            CheckTextButton(session::add) { Text(s.check.add) }
                        }
                        CheckTextButton(session::clear) { Text(s.payment.newCheck) }
                    }
                }
            }
        }
        if (newCheck && state.running == null) shortcuts?.invoke()
    }
}

// These actions replace or detach their own controls during a press. On Android 16
// avoid handing a disappearing ripple to HWUI's RenderThread. Keep press and keyboard
// focus feedback in Compose, and keep the normal Material semantics and hit targets.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CheckFeedback(button: @Composable (MutableInteractionSource?, Boolean) -> Unit) {
    if (Build.VERSION.SDK_INT != 36) {
        button(null, false)
        return
    }
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val focused by interactions.collectIsFocusedAsState()
    CompositionLocalProvider(LocalRippleConfiguration provides null) {
        button(interactions, pressed || focused)
    }
}

@Composable
internal fun CheckTextButton(onClick: () -> Unit, content: @Composable RowScope.() -> Unit) {
    CheckFeedback { interactions, highlighted ->
        TextButton(onClick = onClick, modifier = Modifier.heightIn(min = 48.dp),
            interactionSource = interactions, colors = ButtonDefaults.textButtonColors(
                containerColor = if (highlighted) CsColors.AccentContainer else androidx.compose.ui.graphics.Color.Transparent
            ), content = content)
    }
}

@Composable
private fun CheckButton(label: String, onClick: () -> Unit) {
    CheckFeedback { interactions, highlighted ->
        Button(
            onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).primaryFinish(),
            interactionSource = interactions, shapes = ButtonDefaults.shapes(),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (highlighted) Color.Black.copy(.2f) else Color.Transparent,
                contentColor = CsColors.ButtonInk)
        ) { Text(label, style = MaterialTheme.typography.titleMedium) }
    }
}

private fun AppStrings.origin(item: Evidence): String = when (item.source) {
    Source.QR -> check.qr
    Source.RECORDING -> if (item.audioGap) MediaStrings(this).partialAudio else if (item.reviewedMedia) MediaStrings(this).audioSource else MediaStrings(this).audioTitle
    Source.OCR -> if (item.reviewedMedia) MediaStrings(this).source else MediaStrings(this).title
    Source.SHARED -> check.shared
    else -> when {
        item.payment == null -> check.text
        item.facts.any { it.kind == Kind.MESSAGE } -> "${check.text} + ${check.link}"
        else -> check.link
    }
}

private fun AppStrings.limitation(limit: Limitation): String = when (limit) {
    Limitation.AUDIO_GAP -> MediaStrings(this).gapHint
    Limitation.AUDIO -> MediaStrings(this).audioFailed
    Limitation.MISSING_SPEECH -> MediaStrings(this).speechMissing
    Limitation.SCREENSHOT -> MediaStrings(this).failed
    Limitation.MISSING_PACK -> MediaStrings(this).missing
    Limitation.INTERRUPTED -> check.interrupted
    Limitation.INVALID_PAYMENT -> payment.invalid
    Limitation.TOO_LONG -> payment.tooLong
    Limitation.MULTIPLE_PAYMENTS -> check.duplicate
    else -> check.unsupported
}

internal fun AppStrings.reasonText(reason: Reason, hasCredential: Boolean, paying: Boolean = false): String? =
    when (reason) {
        Reason.MONEY_OUT -> payment.stop
        Reason.PIN_FOR_RECEIPT -> check.pin
        Reason.ADVANCE_PAYMENT -> localized(
            "The offer comes with a demand for money. Stop before paying. Check the offer through a contact you find yourself.",
            "प्रस्ताव के साथ पैसे माँगे हैं। भुगतान रोकें। संपर्क खुद ढूँढकर प्रस्ताव की जाँच करें।",
            "ऑफरसोबत पैशांची मागणी केली आहे. पैसे देण्यापूर्वी थांबा. संपर्क स्वतः शोधून खात्री करा.",
            "Offer ke saath paise maange hain. Payment se pehle rukein. Khud contact dhoondhkar offer check karein.")
        Reason.SAFE_TRANSFER -> localized(
            "Someone wants you to move money to a supposedly safe account. Stop and contact your bank using its own app or your card.",
            "सुरक्षित खाते के नाम पर पैसे माँगे हैं। रुकें और अपने बैंक के ऐप या कार्ड से संपर्क पता करें।",
            "सुरक्षित खात्याच्या नावाखाली पैसे मागितले आहेत. थांबा आणि बँकेचे ॲप किंवा कार्ड वापरून संपर्क साधा.",
            "Safe account ke naam pe paise maange hain. Rukein aur bank ke app ya card se contact karein.")
        Reason.PROMISE -> localized(
            "Check the terms independently. Be wary of promised profits or extra fees to withdraw your money.",
            "शर्तें खुद जाँचें। मुनाफ़े के वादे या पैसे निकालने के लिए अलग शुल्क से सावधान रहें।",
            "अटी स्वतः तपासा. नफ्याचे आश्वासन किंवा पैसे काढण्यासाठी जादा शुल्क याबद्दल सावध राहा.",
            "Shartein khud check karein. Profit ke vaade ya paise nikaalne ki extra fee se saavdhan rahein.")
        Reason.COERCION -> if (hasCredential) check.pressuredCode else check.pressure
        Reason.SECRET -> check.code
        Reason.SCREEN -> check.screen
        Reason.PAYMENT -> check.money
        Reason.MANIPULATION -> check.manipulation
        Reason.SCRIPT -> check.script
        Reason.REVIEW_PAYMENT -> if (paying) payment.verify else payment.ask
        Reason.UNCERTAIN -> checkSafeBody
        Reason.UNREADABLE -> null
    }

@Composable
internal fun DecisionPanel(state: CheckState, sources: List<String>) {
    val s = LocalStrings.current
    val d = state.decision
    val relevant = state.items.flatMap { item -> item.facts.filter { it.id in d.factIds } }
    val cue = relevant.firstNotNullOfOrNull { it.cue }
    val recovery = state.recovery
    val guidanceOnly = d.level == Level.NO_CLEAR_WARNING && state.payment == null && recovery.isNotEmpty()
    val title = when (d.level) {
        Level.DANGER -> s.check.danger
        Level.CAUTION -> s.check.caution
        Level.UNABLE -> s.check.unable
        Level.NO_CLEAR_WARNING -> if (state.payment == null && !guidanceOnly) s.checkVerdictSafe else null
    }
    val reason = s.reasonText(d.reason, cue != null, state.intent == PaymentIntent.PAY)
    val ink = when (d.level) {
        Level.DANGER -> CsColors.Danger
        Level.CAUTION -> CsColors.Warn
        else -> CsColors.Accent
    }
    val origins = if (sources.size > 1) sources.filterIndexed { index, _ ->
        relevant.any { it.itemId == state.items[index].id }
    }.joinToString(" + ").ifEmpty { null } else null
    val limitations = d.limitations.map { s.limitation(it) }
    val reply = if (Action.DECLINE in d.actions) when (d.reason) {
        Reason.SECRET -> s.help.code
        Reason.SCREEN -> s.help.remote
        Reason.PAYMENT -> s.help.payment
        else -> s.help.unsure
    }.reply else null
    val visibility = remember { BringIntoViewRequester() }
    LaunchedEffect(state.items, state.intent) {
        withFrameNanos { }
        visibility.bringIntoView()
    }
    val signal = when (d.level) {
        Level.DANGER -> if (CsColors.dark) Color(0xFFFF3E82) else Color(0xFFDC255A)
        Level.CAUTION -> Color(0xFFFFAD38)
        else -> ink
    }
    Column(
        modifier = Modifier.fillMaxWidth().bringIntoViewRequester(visibility).glassPanel(ink, 28.dp)
            .border(1.dp, ink.copy(.34f), RoundedCornerShape(28.dp))
            .drawWithCache {
                val glow = Brush.radialGradient(
                    0f to signal.copy(.56f), .34f to signal.copy(.21f), 1f to signal.copy(0f),
                    center = Offset(46.dp.toPx(), 48.dp.toPx()), radius = 148.dp.toPx())
                val reflection = Brush.radialGradient(listOf(signal.copy(.08f), signal.copy(0f)),
                    Offset(size.width * .83f, 0f), size.width.coerceAtLeast(1f) * .64f)
                onDrawBehind {
                    drawRect(reflection)
                    drawRect(glow)
                }
            }.padding(20.dp).semantics(mergeDescendants = true) {
                heading()
                liveRegion = if (d.level == Level.DANGER) LiveRegionMode.Assertive else LiveRegionMode.Polite
            },
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (title != null) {
            val small = LocalDensity.current.fontScale > 1.3f
            Row(Modifier.padding(bottom = 5.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                if (!small) {
                    val bevel = RoundedCornerShape(18.dp)
                    Box(Modifier.size(54.dp)
                        .background(Brush.verticalGradient(listOf(Color.White.copy(.16f), signal.copy(.22f), signal.copy(.66f))), bevel)
                        .border(1.dp, Brush.linearGradient(listOf(Color.White.copy(.72f),
                            ink.copy(.14f), ink.copy(.54f))), bevel), contentAlignment = Alignment.Center) {
                        Icon(when (d.level) {
                            Level.DANGER -> Icons.Outlined.GppBad
                            Level.CAUTION -> Icons.Outlined.WarningAmber
                            else -> Icons.Outlined.Info
                        }, null, Modifier.size(31.dp), tint = CsColors.TextPrimary)
                    }
                }
                Text(title, color = ink, style = if (small) MaterialTheme.typography.headlineSmall
                    else if (d.level == Level.DANGER) MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.SemiBold)
                    else MaterialTheme.typography.displaySmall)
            }
        }
        if (reason != null && !guidanceOnly) Text(reason, color = CsColors.TextPrimary, style = MaterialTheme.typography.bodyLarge)
        if (state.amountConflict) Text(s.amountConflict, fontWeight = FontWeight.Bold, color = CsColors.Warn)
        if (state.items.any { it.uncheckedLink }) Text(s.linkUnchecked, color = CsColors.TextSecondary)
        if (recovery.isNotEmpty())
            Text(s.recoveryQuestion(recovery), fontWeight = FontWeight.Bold, color = CsColors.TextPrimary)
        if (cue != null) {
            val masked = when (cue) {
                Cue.OTP -> "OTP ••••••"
                Cue.PIN -> "PIN ••••"
                Cue.CVV -> "CVV •••"
                Cue.CODE -> "••••••"
            }
            // Only replace the visual mask. Describing the entire panel duplicates its speech.
            val name = when (s) {
                AppStrings.HI, AppStrings.MR -> when (cue) {
                    Cue.OTP -> "ओ टी पी"
                    Cue.PIN -> "पिन"
                    Cue.CVV -> "सी वी वी"
                    Cue.CODE -> null
                }
                else -> cue.name.takeUnless { cue == Cue.CODE }
            }
            val spoken = listOfNotNull(name, s.check.hiddenCode).joinToString(". ")
            // A confirmed pressure cue can explain a combined warning without echoing private input.
            val pressure = relevant.firstOrNull { it.confirmed && it.stage == Stage.PRESSURE }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
                itemVerticalAlignment = Alignment.CenterVertically) {
                Text(masked, Modifier.background(ink.copy(.1f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 7.dp).clearAndSetSemantics { text = AnnotatedString(spoken) },
                    color = ink, fontWeight = FontWeight.SemiBold)
                if (d.level == Level.DANGER && pressure != null) {
                    // The live warning stays concise. TalkBack users can focus the supporting cue separately.
                    Row(Modifier.semantics(mergeDescendants = true) {}
                        .border(1.dp, ink.copy(.4f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Outlined.WarningAmber, null, Modifier.size(18.dp), tint = ink)
                        Text(SummaryStrings(s).label(pressure.kind), style = MaterialTheme.typography.labelLarge, color = ink)
                    }
                }
            }
        }
        limitations.forEach { Text(it, color = CsColors.TextPrimary) }
        if (origins != null) Text(origins, color = ink, fontWeight = FontWeight.SemiBold)
        if (reply != null) {
            Text(s.help.response, color = ink, fontWeight = FontWeight.SemiBold)
            Text("“$reply”", color = CsColors.TextPrimary)
        }
    }
}
