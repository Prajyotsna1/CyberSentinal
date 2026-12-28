package com.example.scamcallmonitor.ui.practice

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.scamcallmonitor.detection.check.Level
import com.example.scamcallmonitor.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun PracticeEntry(open: () -> Unit, index: Int = 0, count: Int = 1) {
    val s = LocalStrings.current
    val copy = remember(s) { PracticeStrings(s) }
    ActionRow(copy.title, Icons.Outlined.School, CsColors.Accent,
        subtitle = copy.intro, index = index, count = count, onClick = open)
}

private fun Topic.icon() = when (this) {
    Topic.DELIVERY -> Icons.Outlined.LocalShipping
    Topic.UPI -> Icons.Outlined.Payments
    Topic.FAMILY -> Icons.Outlined.People
    Topic.INVESTMENT -> Icons.AutoMirrored.Outlined.TrendingUp
    Topic.BANK -> Icons.Outlined.AccountBalance
    Topic.POLICE -> Icons.Outlined.LocalPolice
    Topic.TASKS -> Icons.Outlined.WorkOutline
    Topic.LOAN -> Icons.AutoMirrored.Outlined.ReceiptLong
}

@Composable
private fun Topic.tint() = when (this) {
    Topic.DELIVERY -> CsColors.CatCourier
    Topic.UPI -> CsColors.CatJobTask
    Topic.FAMILY -> CsColors.CatLoanLottery
    Topic.INVESTMENT -> CsColors.CatInvestment
    Topic.BANK -> CsColors.CatBankKyc
    Topic.POLICE -> CsColors.CatFakePolice
    Topic.TASKS -> CsColors.CatOtpDuringCall
    Topic.LOAN -> CsColors.CatOther
}

// A practice session owns only synthetic messages and local choices. No history, share or call handles.
@Composable
internal fun PracticeScreen(exit: () -> Unit) {
    val s = LocalStrings.current
    val copy = remember(s) { PracticeStrings(s) }
    val pairs = remember(s) { s.practicePairs }
    var current by remember(s) { mutableStateOf<PracticePair?>(null) }
    var progress by remember(s) { mutableStateOf(PracticeProgress()) }
    val completed = progress.completed
    val animated = animateFloatAsState(completed.size.toFloat(), tween(420), label = "Completed pairs")
    fun back() { if (current == null) exit() else current = null }
    BackHandler { back() }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            IconButton(onClick = ::back, modifier = Modifier.size(48.dp).glassPanel()) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, s.back)
            }
            Text(copy.title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center, color = CsColors.TextPrimary)
            Spacer(Modifier.width(48.dp))
        }
        val pair = current
        if (pair == null) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                PracticeMeter(completed.size, pairs.size, animated, copy)
                pairs.firstOrNull { it.topic == progress.suggested }?.let { retry ->
                    Column(Modifier.fillMaxWidth().glassPanel().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(copy.suggested, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                        GlowButton("${copy.title} · ${retry.title}", { current = s.followUp(retry) }, icon = Icons.Outlined.Refresh)
                    }
                }
                Text(copy.topics, Modifier.padding(start = 4.dp, top = 4.dp).semantics { heading() },
                    style = MaterialTheme.typography.titleLarge)
                TopicGrid(pairs, completed, copy) { current = it }
                if (completed.isNotEmpty()) {
                    TextButton(onClick = { progress = PracticeProgress() },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Icon(Icons.Outlined.RestartAlt, null, Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(copy.reset)
                    }
                }
            }
        } else {
            PairExercise(pair, copy) { missedDemand ->
                progress = progress.finish(pair.topic, missedDemand)
                current = null
            }
        }
    }
}

@Composable
private fun TopicGrid(pairs: List<PracticePair>, completed: Set<Topic>, copy: PracticeStrings, open: (PracticePair) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val stacked = maxWidth < 312.dp || LocalDensity.current.fontScale > 1.25f
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            pairs.chunked(if (stacked) 1 else 2).forEach { row ->
                val size = if (stacked) Modifier else Modifier.height(IntrinsicSize.Min)
                Row(Modifier.fillMaxWidth().then(size), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { item ->
                        val done = item.topic in completed
                        val tint = item.topic.tint()
                        val trailing = if (done) Icons.Outlined.CheckCircle else Icons.AutoMirrored.Outlined.KeyboardArrowRight
                        val state = Modifier.semantics { if (done) stateDescription = copy.done }
                        if (stacked) {
                            ActionRow(item.title, item.topic.icon(), tint, state, trailing = trailing) { open(item) }
                        } else {
                            CheckFeedback { feedback, highlighted ->
                                val source = feedback ?: remember { MutableInteractionSource() }
                                Column(
                                    Modifier.weight(1f).fillMaxHeight().pressScale(source)
                                        .glassPanel(if (done) androidx.compose.ui.graphics.lerp(tint, CsColors.Safe, .52f) else tint, vivid = true)
                                        .background(if (highlighted) CsColors.AccentContainer else Color.Transparent)
                                        .then(state).clickable(source, LocalIndication.current, role = Role.Button) { open(item) }
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically) {
                                        IconTile(item.topic.icon(), tint)
                                        Icon(trailing, null, Modifier.size(21.dp),
                                            tint = if (done) CsColors.Safe else CsColors.TextMuted)
                                    }
                                    Text(item.title, Modifier.padding(top = 24.dp), style = MaterialTheme.typography.titleMedium)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private enum class Choice { PAUSE, ROUTINE }

@Composable
private fun PairExercise(pair: PracticePair, copy: PracticeStrings, finish: (Boolean) -> Unit) {
    val examples = remember(pair) { listOf(pair.demand, pair.ordinary).shuffled() }
    var index by remember(pair) { mutableIntStateOf(0) }
    var missedDemand by remember(pair) { mutableStateOf(false) }
    val example = examples[index]
    key(example) {
        var choice by remember { mutableStateOf<Choice?>(null) }
        val level by produceState<Level?>(null) {
            value = withContext(Dispatchers.Default) { example.assess().level }
        }
        val answer = choice
        val tint = pair.topic.tint()
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 8.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { heading() },
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                IconTile(pair.topic.icon(), tint)
                Text(pair.title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                Text("${index + 1} / 2", color = CsColors.TextSecondary, style = MaterialTheme.typography.labelLarge)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(2) { step ->
                    Spacer(Modifier.weight(1f).height(5.dp).background(
                        if (step <= index) CsColors.Accent else CsColors.Divider, CircleShape))
                }
            }
            Text("“${example.message}”", Modifier.fillMaxWidth().glassPanel(tint).padding(20.dp),
                style = MaterialTheme.typography.titleLarge, fontSize = 20.sp, lineHeight = 29.sp)
            if (answer == null) {
                Text(copy.question, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                Choice.entries.forEach { option ->
                    ActionRow(if (option == Choice.PAUSE) copy.pause else copy.routine,
                        if (option == Choice.PAUSE) Icons.Outlined.PauseCircle else Icons.Outlined.Inbox, CsColors.Accent
                    ) { choice = option }
                }
                Text(copy.privacy, color = CsColors.TextSecondary, style = MaterialTheme.typography.bodyMedium)
            } else {
                Text(if (answer == Choice.PAUSE) copy.pause else copy.routine,
                    Modifier.align(Alignment.End).background(CsColors.AccentContainer,
                        RoundedCornerShape(20.dp, 20.dp, 5.dp, 20.dp)).padding(horizontal = 16.dp, vertical = 12.dp),
                    color = CsColors.OnAccentContainer, style = MaterialTheme.typography.bodyLarge)
                val verdict = level
                if (verdict == null) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                } else {
                    AnswerFeedback(example, verdict, answer, copy)
                    if (index == 1) ReviewFirstMessage(examples.first(), copy)
                    GlowButton(if (index == 0) copy.next else copy.finish, {
                        if (example == pair.demand) missedDemand = answer == Choice.ROUTINE
                        if (index == 0) index = 1 else finish(missedDemand)
                    }, icon = if (index == 0) Icons.AutoMirrored.Outlined.ArrowForward else Icons.Outlined.Done)
                }
            }
        }
    }
}

@Composable
private fun AnswerFeedback(example: Example, verdict: Level, answer: Choice, copy: PracticeStrings) {
    val s = LocalStrings.current
    val warning = verdict == Level.DANGER || verdict == Level.CAUTION
    val feedback = when {
        verdict == Level.UNABLE -> s.check.unsupported
        warning && answer == Choice.PAUSE -> copy.yes
        warning -> copy.reconsider
        answer == Choice.PAUSE -> copy.careful
        else -> copy.ordinary
    }
    val (label, tint) = when (verdict) {
        Level.DANGER -> s.check.danger to CsColors.Danger
        Level.CAUTION -> s.check.caution to CsColors.Warn
        Level.NO_CLEAR_WARNING -> s.checkVerdictSafe to CsColors.Accent
        Level.UNABLE -> s.check.unable to CsColors.TextSecondary
    }
    val reveal = remember { BringIntoViewRequester() }
    LaunchedEffect(Unit) { reveal.bringIntoView() }
    Column(Modifier.fillMaxWidth().bringIntoViewRequester(reveal).glassPanel(tint)
        .padding(18.dp).semantics(mergeDescendants = true) {
            heading()
            liveRegion = LiveRegionMode.Polite
        }, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (warning) Icons.Outlined.WarningAmber else Icons.Outlined.Info, null, tint = tint)
            Text(label, color = tint, fontWeight = FontWeight.SemiBold)
        }
        Text(feedback, style = MaterialTheme.typography.titleLarge, fontSize = 19.sp, lineHeight = 25.sp)
        Text(example.explanation, color = CsColors.TextSecondary, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun ReviewFirstMessage(first: Example, copy: PracticeStrings) {
    var expanded by remember { mutableStateOf(false) }
    val toggle = { expanded = !expanded }
    ActionRow(if (expanded) copy.hide else copy.compare, Icons.Outlined.Forum, CsColors.Accent,
        modifier = Modifier.semantics {
            if (expanded) collapse { toggle(); true } else expand { toggle(); true }
        },
        trailing = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, onClick = toggle)
    if (expanded) {
        val reveal = remember { BringIntoViewRequester() }
        LaunchedEffect(Unit) { reveal.bringIntoView() }
        Column(Modifier.fillMaxWidth().glassPanel().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("“${first.message}”", Modifier.bringIntoViewRequester(reveal), fontWeight = FontWeight.SemiBold)
            Text(first.explanation, color = CsColors.TextSecondary)
        }
    }
}
