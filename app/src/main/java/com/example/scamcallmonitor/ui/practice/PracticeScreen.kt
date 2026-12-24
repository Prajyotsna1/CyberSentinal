package com.example.scamcallmonitor.ui.practice

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.scamcallmonitor.detection.check.Level
import com.example.scamcallmonitor.ui.CsColors
import com.example.scamcallmonitor.ui.LocalStrings
import com.example.scamcallmonitor.ui.check
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun PracticeEntry(open: () -> Unit) {
    val s = LocalStrings.current
    val copy = remember(s) { PracticeStrings(s) }
    Card(onClick = open, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CsColors.AccentContainer)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Outlined.School, null, tint = CsColors.Accent)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(copy.title, fontWeight = FontWeight.Bold, color = CsColors.Accent, fontSize = 18.sp)
                Text(copy.intro, color = CsColors.TextPrimary, fontSize = 14.sp, lineHeight = 20.sp)
            }
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = CsColors.Accent)
        }
    }
}

private fun Topic.icon() = when (this) {
    Topic.DELIVERY -> Icons.Outlined.LocalShipping
    Topic.UPI -> Icons.Outlined.Payments
    Topic.FAMILY -> Icons.Outlined.People
    Topic.INVESTMENT -> Icons.AutoMirrored.Outlined.TrendingUp
    Topic.BANK -> Icons.Outlined.AccountBalance
    Topic.POLICE -> Icons.Outlined.LocalPolice
}

// A practice session owns only synthetic messages and local choices. No history, share or call handles.
@Composable
internal fun PracticeScreen(exit: () -> Unit) {
    val s = LocalStrings.current
    val copy = remember(s) { PracticeStrings(s) }
    var topic by remember { mutableStateOf<Topic?>(null) }
    var completed by remember { mutableStateOf(emptySet<Topic>()) }
    fun back() { if (topic == null) exit() else topic = null }
    BackHandler { back() }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = ::back) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, s.back) }
            Text(copy.title, Modifier.weight(1f).semantics { heading() }, fontSize = 23.sp,
                fontWeight = FontWeight.Bold, color = CsColors.Accent)
            Icon(Icons.Outlined.School, null, tint = CsColors.Accent)
        }
        val pair = s.practicePairs.find { it.topic == topic }
        if (pair == null) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(copy.topics, Modifier.semantics { heading() }, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                Text(copy.privacy, color = CsColors.TextSecondary)
                val pairs = s.practicePairs
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(copy.progress(completed.size, pairs.size), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        color = CsColors.Accent, fontWeight = FontWeight.SemiBold)
                    LinearProgressIndicator(progress = { completed.size.toFloat() / pairs.size },
                        modifier = Modifier.fillMaxWidth().clearAndSetSemantics { },
                        color = CsColors.Accent, trackColor = CsColors.Outline)
                }
                pairs.forEach { item ->
                    val done = item.topic in completed
                    Card(onClick = { topic = item.topic }, modifier = Modifier.fillMaxWidth().semantics {
                            if (done) stateDescription = copy.done
                        },
                        colors = CardDefaults.cardColors(containerColor = CsColors.Surface),
                        border = BorderStroke(1.dp, CsColors.Outline)) {
                        Row(Modifier.heightIn(min = 66.dp).padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            Icon(item.topic.icon(), null, tint = CsColors.Accent)
                            Text(item.title, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                            if (done) Icon(Icons.Outlined.CheckCircle, null, tint = CsColors.Accent)
                            else Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = CsColors.TextMuted)
                        }
                    }
                }
            }
        } else {
            PairExercise(pair, copy) {
                completed = completed + pair.topic
                topic = null
            }
        }
    }
}

private enum class Choice { PAUSE, ROUTINE }

@Composable
private fun PairExercise(pair: PracticePair, copy: PracticeStrings, finish: () -> Unit) {
    val s = LocalStrings.current
    val examples = remember(pair) { listOf(pair.demand, pair.ordinary).shuffled() }
    var index by remember(pair) { mutableIntStateOf(0) }
    val example = examples[index]
    key(example) {
        var choice by remember { mutableStateOf<Choice?>(null) }
        val level by produceState<Level?>(null) {
            value = withContext(Dispatchers.Default) { example.assess().level }
        }
        val answer = choice
        key(answer) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("${pair.title}  ·  ${index + 1} / 2", Modifier.semantics { heading() },
                    fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(2) { step ->
                        Spacer(Modifier.weight(1f).height(4.dp).background(
                            if (step <= index) CsColors.Accent else CsColors.Outline, RoundedCornerShape(4.dp)))
                    }
                }
                Text("“${example.message}”", Modifier.fillMaxWidth()
                    .background(CsColors.SurfaceRaised, RoundedCornerShape(18.dp)).padding(20.dp),
                    fontSize = 20.sp, lineHeight = 29.sp)
                if (answer == null) {
                    Text(copy.question, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Choice.entries.forEach { option ->
                        OutlinedButton(onClick = { choice = option },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
                            shape = RoundedCornerShape(14.dp), border = BorderStroke(1.dp, CsColors.Accent)) {
                            Text(if (option == Choice.PAUSE) copy.pause else copy.routine, fontSize = 16.sp)
                        }
                    }
                    Text(copy.privacy, color = CsColors.TextSecondary, fontSize = 14.sp)
                } else {
                    val verdict = level
                    if (verdict == null) {
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                    } else {
                        val warning = verdict == Level.DANGER || verdict == Level.CAUTION
                        val feedback = when {
                            verdict == Level.UNABLE -> s.check.unsupported
                            warning && answer == Choice.PAUSE -> copy.yes
                            warning -> copy.reconsider
                            answer == Choice.PAUSE -> copy.careful
                            else -> copy.ordinary
                        }
                        val label = when (verdict) {
                            Level.DANGER -> s.check.danger
                            Level.CAUTION -> s.check.caution
                            Level.NO_CLEAR_WARNING -> s.checkVerdictSafe
                            Level.UNABLE -> s.check.unable
                        }
                        Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {
                            heading()
                            liveRegion = LiveRegionMode.Polite
                        }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(label, color = if (warning) CsColors.Warn else CsColors.TextSecondary,
                                fontWeight = FontWeight.SemiBold)
                            Text(feedback, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            Text(example.explanation, lineHeight = 24.sp)
                        }
                        if (index == 1) {
                            var expanded by remember { mutableStateOf(false) }
                            OutlinedButton(onClick = { expanded = !expanded },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                                Text(if (expanded) copy.hide else copy.compare)
                            }
                            if (expanded) {
                                Column(Modifier.fillMaxWidth().background(CsColors.SurfaceRaised, RoundedCornerShape(16.dp))
                                    .padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("“${examples.first().message}”", fontWeight = FontWeight.SemiBold)
                                    Text(examples.first().explanation, color = CsColors.TextSecondary)
                                }
                            }
                        }
                        Button(onClick = { if (index == 0) index = 1 else finish() },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                            Text(if (index == 0) copy.next else copy.finish, fontSize = 16.sp)
                        }
                    }
                }
            }
        }
    }
}
