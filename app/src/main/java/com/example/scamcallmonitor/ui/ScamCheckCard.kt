package com.example.scamcallmonitor.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import androidx.activity.result.contract.ActivityResultContracts
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ManageSearch
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.scamcallmonitor.SharedInput
import com.example.scamcallmonitor.media.*
import com.example.scamcallmonitor.history.CheckSummary
import com.example.scamcallmonitor.history.LocalHistory
import com.example.scamcallmonitor.ui.history.ReviewSummary
import com.example.scamcallmonitor.ui.history.SummaryStrings
import com.example.scamcallmonitor.detection.*
import com.example.scamcallmonitor.detection.check.*
import com.example.scamcallmonitor.ui.help.help
import com.example.scamcallmonitor.ui.help.CheckInStrings
import kotlinx.coroutines.*

@Composable
internal fun ScamCheckCard(
    modifier: Modifier = Modifier,
    onHelp: (() -> Unit)? = null,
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
                        response.data?.getBooleanExtra(MediaActivity.AUDIO_GAP, false) == true)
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
    Card(
        modifier = modifier.fillMaxWidth().semantics { isTraversalGroup = true },
        colors = CardDefaults.cardColors(containerColor = CsColors.Surface),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, CsColors.Outline)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.AutoMirrored.Outlined.ManageSearch, null, tint = CsColors.Accent)
                Column {
                    Text(s.checkTitle, Modifier.semantics { heading() }, fontWeight = FontWeight.Bold, color = CsColors.TextPrimary)
                    if (state.items.isEmpty()) Text(s.checkSubtitle, fontSize = 13.sp, color = CsColors.TextSecondary)
                }
            }
            if (state.items.isNotEmpty()) {
                val labels = state.items.map { s.origin(it) }
                val sources = labels.mapIndexed { index, label ->
                    if (labels.count { it == label } > 1) "$label ${index + 1}" else label
                }
                Text(sources.joinToString("  +  "), fontSize = 14.sp, color = CsColors.TextSecondary)
                if (!state.adding) state.payment?.let { PaymentReview(it, state.intent, session::select) }
                state.items.forEach { item ->
                    item.reportedPaise?.let {
                        Text(MediaStrings(s).amount + " · ₹" + java.math.BigDecimal.valueOf(it, 2).toPlainString(),
                            color = CsColors.TextSecondary)
                    }
                }
                DecisionPanel(state, sources)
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
                    OutlinedButton(onClick = onHelp, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text(s.help.title)
                    }
                }
                if (onCheckIn != null && !state.adding) {
                    TextButton(onClick = onCheckIn, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text(remember(s) { CheckInStrings(s) }.title)
                    }
                }
                if (history != null && !state.adding && state.decision.level != Level.UNABLE) {
                    var saved by remember(state.id, state.revision) { mutableStateOf(false) }
                    var review by remember(state.id, state.revision) { mutableStateOf<CheckSummary?>(null) }
                    val copy = remember(s) { SummaryStrings(s) }
                    TextButton(onClick = {
                        if (!session.expire()) review = CheckSummary.fromCheck(state)
                    }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(copy.review) }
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
                if (!state.adding) {
                    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        if (state.items.size == 2) {
                            TextButton(onClick = session::undo, modifier = Modifier.heightIn(min = 48.dp)) { Text(s.check.undo) }
                        } else if (state.decision.level != Level.UNABLE) {
                            TextButton(onClick = session::add, modifier = Modifier.heightIn(min = 48.dp)) { Text(s.check.add) }
                        }
                        TextButton(onClick = session::clear, modifier = Modifier.heightIn(min = 48.dp)) { Text(s.payment.newCheck) }
                    }
                }
            }
        }
    }
}

@Composable
private fun CheckButton(label: String, onClick: () -> Unit) {
    Button(
        onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(containerColor = CsColors.Accent, contentColor = CsColors.OnAccent)
    ) { Text(label, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
}

@Composable
private fun CheckInput(
    restorePicker: Boolean, onRestored: () -> Unit, onEdit: () -> Unit,
    onCheck: (String, Limitation?) -> Unit, onMedia: (String?) -> Unit, onChoose: () -> Unit
) {
    val s = LocalStrings.current
    var draft by remember { mutableStateOf("") }
    // Never save a draft or the text field's internal editing state in the activity bundle.
    CompositionLocalProvider(LocalSaveableStateRegistry provides null) {
        OutlinedTextField(
            value = draft,
            onValueChange = {
                onEdit()
                if (it.length > TextScamChecker.MAX_CHARS) onCheck("", Limitation.TOO_LONG)
                else draft = it
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp).semantics { password(); contentDescription = s.checkSubtitle },
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password),
            visualTransformation = { input ->
                TransformedText(AnnotatedString(input.text.map { if (it.isDigit()) '•' else it }.joinToString("")), OffsetMapping.Identity)
            },
            shape = RoundedCornerShape(12.dp), minLines = 3, maxLines = 6,
            placeholder = { Text(s.checkHint, color = CsColors.TextMuted, fontSize = 14.sp) },
            trailingIcon = {
                if (draft.isNotEmpty()) {
                    IconButton(onClick = { draft = ""; onEdit() }) {
                        Icon(Icons.Outlined.Close, s.clear, tint = CsColors.TextSecondary)
                    }
                }
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = CsColors.Accent, unfocusedBorderColor = CsColors.Outline,
                focusedTextColor = CsColors.TextPrimary, unfocusedTextColor = CsColors.TextPrimary,
                cursorColor = CsColors.Accent
            )
        )
    }
    CheckButton(s.checkButton) { onCheck(draft, if (draft.isBlank()) Limitation.UNSUPPORTED else null) }
    if (draft.isEmpty()) {
        val copy = remember(s) { MediaStrings(s) }
        val pickerFocus = remember { FocusRequester() }
        val pickerView = remember { BringIntoViewRequester() }
        LaunchedEffect(restorePicker) {
            if (restorePicker) {
                pickerView.bringIntoView()
                pickerFocus.requestFocus()
                onRestored()
            }
        }
        OutlinedButton(onClick = onChoose, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .bringIntoViewRequester(pickerView).focusRequester(pickerFocus)
            .focusProperties { canFocus = true }, shape = RoundedCornerShape(12.dp)) {
            Icon(Icons.Outlined.QrCodeScanner, null)
            Spacer(Modifier.width(10.dp))
            Text(s.payment.pickQr)
        }
        OutlinedButton(onClick = { onMedia(null) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            shape = RoundedCornerShape(12.dp)) {
            Icon(Icons.Outlined.DocumentScanner, null)
            Spacer(Modifier.width(10.dp))
            Text(copy.pick)
        }
        Text(copy.limits, color = CsColors.TextSecondary, fontSize = 13.sp, lineHeight = 19.sp)
        var choosing by remember { mutableStateOf(false) }
        OutlinedButton(onClick = { choosing = !choosing }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            shape = RoundedCornerShape(12.dp)) {
            Icon(Icons.Outlined.GraphicEq, null)
            Spacer(Modifier.width(10.dp))
            Text(copy.audioPick)
        }
        if (choosing) {
            Text(copy.audioLimits, color = CsColors.TextSecondary)
            Text(copy.experimental, color = CsColors.TextSecondary)
            Text(copy.languageLabel, fontWeight = FontWeight.SemiBold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((tag, label) in listOf("en" to "English", "hi" to "हिन्दी", "mr" to "मराठी",
                    "hi-Latn" to "Hinglish")) {
                    FilledTonalButton(onClick = { onMedia(tag) }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(label)
                    }
                }
            }
        }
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
    val title = when (d.level) {
        Level.DANGER -> s.check.danger
        Level.CAUTION -> s.check.caution
        Level.UNABLE -> s.check.unable
        Level.NO_CLEAR_WARNING -> if (state.payment == null) s.checkVerdictSafe else null
    }
    val reason = s.reasonText(d.reason, cue != null, state.intent == PaymentIntent.PAY)
    val (surface, ink) = when (d.level) {
        Level.DANGER -> CsColors.DangerContainer to CsColors.Danger
        Level.CAUTION -> CsColors.WarnContainer to CsColors.Warn
        else -> CsColors.SurfaceRaised to CsColors.TextPrimary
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
    Column(
        modifier = Modifier.fillMaxWidth().bringIntoViewRequester(visibility).background(surface, RoundedCornerShape(12.dp))
            .padding(14.dp).semantics(mergeDescendants = true) {
                heading()
                liveRegion = if (d.level == Level.DANGER) LiveRegionMode.Assertive else LiveRegionMode.Polite
            },
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (title != null) Text(title, color = ink, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        if (reason != null) Text(reason, color = CsColors.TextPrimary)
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
            Text(masked, Modifier.clearAndSetSemantics { text = AnnotatedString(spoken) },
                color = ink, fontWeight = FontWeight.SemiBold)
        }
        limitations.forEach { Text(it, color = CsColors.TextPrimary) }
        if (origins != null) Text(origins, color = ink, fontWeight = FontWeight.SemiBold)
        if (reply != null) {
            Text(s.help.response, color = ink, fontWeight = FontWeight.SemiBold)
            Text("“$reply”", color = CsColors.TextPrimary)
        }
    }
}
