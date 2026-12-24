package com.example.scamcallmonitor.ui.help

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.ScreenShare
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.scamcallmonitor.ui.CsColors
import com.example.scamcallmonitor.ui.LocalStrings

private enum class Page { CHOICES, ADVICE, VERIFY, RECOVERY }
private enum class Exposure { MONEY, SCREEN, SECRET }

@Composable
internal fun HelpEntry(onClick: () -> Unit) {
    val s = LocalStrings.current.help
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .background(CsColors.AccentContainer).clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 60.dp).padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(Icons.Outlined.Support, null, tint = CsColors.Accent)
        Column(Modifier.weight(1f)) {
            Text(s.title, color = CsColors.Accent, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Text(s.subtitle, color = CsColors.TextPrimary, fontSize = 14.sp)
        }
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = CsColors.Accent)
    }
}

@Composable
internal fun HelpNow(
    onClose: () -> Unit,
    duringCall: Boolean = false,
    onCheckIn: (() -> Unit)? = null,
    open: (HelpDestination) -> Boolean
) {
    val strings = LocalStrings.current
    val s = strings.help
    // Entirely transient, including the choices and the previous page. No input from the checker.
    var stack by remember { mutableStateOf(listOf(Page.CHOICES)) }
    var advice by remember { mutableStateOf<Advice?>(null) }
    var exposures by remember { mutableStateOf(emptySet<Exposure>()) }
    val activity = androidx.activity.compose.LocalActivity.current
    val page = stack.last()
    fun back() {
        if (stack.size > 1) stack = stack.dropLast(1) else onClose()
    }
    fun recover(vararg selected: Exposure) {
        exposures = selected.toSet()
        stack = stack + Page.RECOVERY
    }

    Dialog(onDismissRequest = ::back, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = CsColors.Bg) {
            Column(Modifier.safeDrawingPadding()) {
                Row(Modifier.fillMaxWidth().padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (stack.size > 1) {
                        IconButton(onClick = ::back) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, strings.back)
                        }
                    } else {
                        Icon(Icons.Outlined.Support, null, Modifier.padding(horizontal = 12.dp), tint = CsColors.Accent)
                    }
                    val title = when (page) {
                        Page.RECOVERY -> s.recovery
                        Page.VERIFY -> s.verify
                        else -> if (duringCall) strings.callHelp.title else s.title
                    }
                    Text(title, Modifier.weight(1f).semantics {
                        heading()
                        paneTitle = title
                    },
                        fontSize = 21.sp, fontWeight = FontWeight.Bold)
                    IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, strings.close) }
                }
                key(page) {
                    Column(
                        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(18.dp, 6.dp, 18.dp, 24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        when (page) {
                            Page.CHOICES -> {
                                Guidance(s.pause)
                                if (duringCall) {
                                    Text(strings.callHelp.note, color = CsColors.TextSecondary)
                                } else {
                                    Action(s.loss, Icons.Outlined.AccountBalance, primary = true) { recover(Exposure.MONEY) }
                                    Action(s.already, Icons.Outlined.Healing) { recover() }
                                }
                                Text(s.question, Modifier.padding(top = 6.dp).semantics { heading() },
                                    fontWeight = FontWeight.Bold)
                                listOf(
                                    s.code to Icons.Outlined.Lock,
                                    s.payment to Icons.Outlined.Payments,
                                    s.remote to Icons.AutoMirrored.Outlined.ScreenShare,
                                    s.threat to Icons.Outlined.WarningAmber,
                                    s.unsure to Icons.AutoMirrored.Outlined.HelpOutline
                                ).forEach { (choice, icon) ->
                                    Action(choice.request, icon) {
                                        advice = choice
                                        stack = stack + Page.ADVICE
                                    }
                                }
                                Action(s.verify, Icons.AutoMirrored.Outlined.FactCheck) { stack = stack + Page.VERIFY }
                            }
                            Page.ADVICE -> advice?.let { choice ->
                                Text(s.selection + " · " + choice.request, color = CsColors.TextSecondary)
                                Guidance(choice.action)
                                Text(s.response, color = CsColors.Accent, fontWeight = FontWeight.SemiBold)
                                Text("“" + choice.reply + "”", fontSize = 18.sp, lineHeight = 26.sp)
                                Text(s.avoid)
                                Action(s.verify, Icons.AutoMirrored.Outlined.FactCheck, primary = true) { stack = stack + Page.VERIFY }
                                Action(s.already, Icons.Outlined.Healing) {
                                    when (choice) {
                                        s.remote -> recover(Exposure.SCREEN)
                                        s.payment -> recover(Exposure.MONEY)
                                        s.code -> recover(Exposure.SECRET)
                                        else -> recover()
                                    }
                                }
                            }
                            Page.VERIFY -> {
                                Guidance(s.avoid)
                                Text(s.bankSteps)
                                External(s.directory, HelpDestination.SANCHAR_SAATHI, open)
                                Text(s.family)
                                Text(s.delivery)
                                Text(s.investment)
                                External("SEBI Check", HelpDestination.SEBI_CHECK, open)
                                SuspiciousCommunication(open)
                                Action(s.already, Icons.Outlined.Healing) { recover() }
                            }
                            Page.RECOVERY -> Recovery(exposures, { exposures = it }, open)
                        }
                        if (duringCall) {
                            Text(strings.callHelp.returnHint, color = CsColors.TextSecondary)
                            Action(strings.callHelp.leave, Icons.Outlined.PhoneInTalk) {
                                onClose()
                                activity?.moveTaskToBack(true)
                            }
                        }
                        if (onCheckIn != null) {
                            Action(remember(strings) { CheckInStrings(strings) }.title, Icons.Outlined.People, onClick = onCheckIn)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Recovery(
    selected: Set<Exposure>,
    update: (Set<Exposure>) -> Unit,
    open: (HelpDestination) -> Boolean
) {
    val s = LocalStrings.current.help
    Text(s.choose, color = CsColors.TextSecondary)
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(Exposure.MONEY to s.moneySent, Exposure.SCREEN to s.screen, Exposure.SECRET to s.secret)
            .forEach { (item, label) ->
                val checked = item in selected
                FilterChip(
                    selected = checked,
                    onClick = { update(if (checked) selected - item else selected + item) },
                    label = { Text(label) },
                    leadingIcon = if (checked) { { Icon(Icons.Outlined.Check, null, Modifier.size(18.dp)) } } else null,
                    modifier = Modifier.heightIn(min = 48.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CsColors.Accent, selectedLabelColor = CsColors.OnAccent,
                        selectedLeadingIconColor = CsColors.OnAccent
                    )
                )
            }
    }
    val skip = selected.isEmpty()
    if (skip || Exposure.SCREEN in selected) Guidance(s.disconnect)
    if (skip || Exposure.MONEY in selected) {
        Text(s.dialHint, color = CsColors.TextSecondary, fontSize = 14.sp)
        External(s.dial, HelpDestination.DIAL, open)
        BankHelp(open)
    }
    if (skip || Exposure.SECRET in selected) Text(s.secure)
    if (!skip && Exposure.MONEY !in selected) {
        Action(s.loss, Icons.Outlined.AccountBalance, primary = true) { update(selected + Exposure.MONEY) }
    }
    if (skip || Exposure.MONEY in selected) Text(s.evidence, color = CsColors.TextSecondary)
    External(s.report, HelpDestination.CYBERCRIME, open)
    if (skip) SuspiciousCommunication(open)
}

@Composable
private fun SuspiciousCommunication(open: (HelpDestination) -> Boolean) {
    HorizontalDivider()
    Text(LocalStrings.current.help.suspicious)
    External("Chakshu · Sanchar Saathi", HelpDestination.SANCHAR_SAATHI, open)
}

@Composable
private fun BankHelp(open: (HelpDestination) -> Boolean) {
    val s = LocalStrings.current.help
    var expanded by remember { mutableStateOf(false) }
    Action(s.bank, Icons.Outlined.AccountBalance, expanded = expanded) { expanded = !expanded }
    if (expanded) {
        Text(s.bankSteps)
        Text(s.avoid, color = CsColors.Warn)
        External(s.directory, HelpDestination.SANCHAR_SAATHI, open)
    }
}

@Composable
private fun External(label: String, destination: HelpDestination, open: (HelpDestination) -> Boolean) {
    val s = LocalStrings.current.help
    val dial = destination == HelpDestination.DIAL
    var failed by remember(destination) { mutableStateOf(false) }
    Action(label, if (dial) Icons.Outlined.Phone else Icons.AutoMirrored.Outlined.OpenInNew, primary = dial) {
        failed = !open(destination)
    }
    if (failed) Guidance(if (dial) s.noDialler else s.noBrowser + " " + destination.address)
}

@Composable
private fun Guidance(text: String) {
    Text(text, Modifier.fillMaxWidth().background(CsColors.WarnContainer, RoundedCornerShape(14.dp))
        .padding(16.dp).semantics { liveRegion = LiveRegionMode.Polite },
        color = CsColors.Warn, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 24.sp)
}

@Composable
private fun Action(
    text: String, icon: ImageVector, primary: Boolean = false,
    expanded: Boolean? = null, onClick: () -> Unit
) {
    val foreground = if (primary) CsColors.OnAccent else CsColors.TextPrimary
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .background(if (primary) CsColors.Accent else CsColors.SurfaceRaised)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 54.dp).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, null, tint = if (primary) foreground else CsColors.Accent)
        Text(text, Modifier.weight(1f), color = foreground, fontWeight = FontWeight.SemiBold)
        Icon(when (expanded) {
            true -> Icons.Outlined.ExpandLess
            false -> Icons.Outlined.ExpandMore
            null -> Icons.AutoMirrored.Outlined.KeyboardArrowRight
        }, null, tint = foreground)
    }
}
