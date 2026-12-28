package com.example.scamcallmonitor.ui.help

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ShowChart
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.ScreenShare
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.scamcallmonitor.detection.check.Exposure
import com.example.scamcallmonitor.ui.*
import com.example.scamcallmonitor.ui.suiss.Alert

private enum class Page { CHOICES, ADVICE, VERIFY, RECOVERY }
private class HelpPage(val page: Page, val scroll: ScrollState = ScrollState(0))

@Composable
internal fun HelpEntry(compact: Boolean = false, onClick: () -> Unit) {
    val s = LocalStrings.current.help
    val fill = CsColors.DangerContainer
    val accent = CsColors.Danger
    val shape = RoundedCornerShape(24.dp)
    Row(Modifier.clip(shape)
        .clickable(role = Role.Button, onClickLabel = s.subtitle, onClick = onClick)
        .heightIn(min = 48.dp).padding(vertical = 3.dp)
        .background(Brush.verticalGradient(listOf(fill, CsColors.Surface)), shape)
        .border(1.dp, accent.copy(alpha = .26f), shape)
        .padding(horizontal = if (compact) 12.dp else 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (!compact) Icon(Icons.Outlined.Support, null, Modifier.size(19.dp), accent)
        Text(s.title, color = accent, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
internal fun HelpNow(
    onClose: () -> Unit,
    duringCall: Boolean = false,
    onCheckIn: (() -> Unit)? = null,
    initialRecovery: Set<Exposure> = emptySet(),
    open: (HelpDestination) -> Boolean
) {
    val strings = LocalStrings.current
    val s = strings.help
    // The stack retains scroll positions only until Help closes. Never persist a recovery choice.
    var stack by remember {
        mutableStateOf(buildList {
            add(HelpPage(Page.CHOICES))
            if (initialRecovery.isNotEmpty()) add(HelpPage(Page.RECOVERY))
        })
    }
    var advice by remember { mutableStateOf<Advice?>(null) }
    var exposures by remember { mutableStateOf(initialRecovery) }
    val activity = androidx.activity.compose.LocalActivity.current
    val current = stack.last()
    fun back() {
        if (stack.size > 1) stack = stack.dropLast(1) else onClose()
    }
    fun recover(vararg selected: Exposure) {
        exposures = selected.toSet()
        stack = stack + HelpPage(Page.RECOVERY)
    }

    Dialog(onDismissRequest = ::back, properties = DialogProperties(
        usePlatformDefaultWidth = false, decorFitsSystemWindows = false
    )) {
        Column(Modifier.fillMaxSize().sentinelBackdrop().safeDrawingPadding(),
            horizontalAlignment = Alignment.CenterHorizontally) {
            val title = when (current.page) {
                Page.RECOVERY -> s.recovery
                Page.VERIFY -> s.verify
                else -> if (duringCall) strings.callHelp.title else s.title
            }
            Row(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                if (stack.size > 1) {
                    IconButton(onClick = ::back, modifier = Modifier.size(48.dp).glassPanel()) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, strings.back)
                    }
                } else {
                    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        IconTile(Icons.Outlined.Support, CsColors.Danger)
                    }
                }
                Text(title, Modifier.weight(1f).padding(horizontal = 8.dp).semantics { heading(); paneTitle = title },
                    style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                IconButton(onClick = onClose, modifier = Modifier.size(48.dp).glassPanel()) {
                    Icon(Icons.Outlined.Close, strings.close)
                }
            }
            key(current) {
                Column(
                    Modifier.widthIn(max = 640.dp).fillMaxWidth().verticalScroll(current.scroll)
                        .padding(18.dp, 8.dp, 18.dp, 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    when (current.page) {
                        Page.CHOICES -> {
                            Text(s.pause, Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
                                .semantics { heading(); liveRegion = LiveRegionMode.Polite },
                                style = MaterialTheme.typography.headlineMedium)
                            if (duringCall) {
                                Text(strings.callHelp.note, color = CsColors.TextSecondary)
                            } else {
                                GlowButton(s.loss, { recover(Exposure.MONEY) }, icon = Icons.Outlined.AccountBalance)
                                ActionRow(s.already, Icons.Outlined.Healing, CsColors.Accent) { recover() }
                            }
                            Text(s.question, Modifier.padding(start = 4.dp, top = 10.dp).semantics { heading() },
                                style = MaterialTheme.typography.titleLarge)
                            Column(Modifier.fillMaxWidth().glassPanel()) {
                                listOf(
                                    Triple(s.code, Icons.Outlined.Lock, CsColors.Accent),
                                    Triple(s.payment, Icons.Outlined.Payments, CsColors.Safe),
                                    Triple(s.remote, Icons.AutoMirrored.Outlined.ScreenShare, CsColors.CatLoanLottery),
                                    Triple(s.threat, Icons.Outlined.WarningAmber, CsColors.Warn),
                                    Triple(s.unsure, Icons.AutoMirrored.Outlined.HelpOutline, CsColors.TextSecondary)
                                ).forEachIndexed { index, (choice, icon, tint) ->
                                    if (index > 0) HorizontalDivider(Modifier.padding(start = 68.dp, end = 16.dp))
                                    Row(Modifier.fillMaxWidth().clickable(role = Role.Button) {
                                        advice = choice
                                        stack = stack + HelpPage(Page.ADVICE)
                                    }.padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        IconTile(icon, tint)
                                        Text(choice.request, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                                        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = CsColors.TextMuted)
                                    }
                                }
                            }
                            ActionRow(s.verify, Icons.AutoMirrored.Outlined.FactCheck, CsColors.Accent) {
                                stack = stack + HelpPage(Page.VERIFY)
                            }
                        }
                        Page.ADVICE -> advice?.let { choice ->
                            Text(s.selection + " · " + choice.request, color = CsColors.TextSecondary)
                            Guidance(choice.action)
                            Text(s.response, Modifier.padding(top = 8.dp).semantics { heading() },
                                style = MaterialTheme.typography.titleMedium)
                            ReplyPreview("“" + choice.reply + "”")
                            Text(s.avoid, color = CsColors.TextSecondary)
                            GlowButton(s.verify, { stack = stack + HelpPage(Page.VERIFY) },
                                icon = Icons.AutoMirrored.Outlined.FactCheck)
                            ActionRow(s.already, Icons.Outlined.Healing, CsColors.Accent) {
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
                            Detail(Icons.Outlined.AccountBalance, s.bankSteps)
                            External(s.directory, HelpDestination.SANCHAR_SAATHI, open)
                            Detail(Icons.Outlined.People, s.family)
                            Detail(Icons.Outlined.LocalShipping, s.delivery)
                            Detail(Icons.AutoMirrored.Outlined.ShowChart, s.investment)
                            External("SEBI Check", HelpDestination.SEBI_CHECK, open)
                            SuspiciousCommunication(open)
                            ActionRow(s.already, Icons.Outlined.Healing, CsColors.Accent) { recover() }
                        }
                        Page.RECOVERY -> Recovery(exposures, { exposures = it }, open)
                    }
                    if (duringCall) {
                        Text(strings.callHelp.returnHint, color = CsColors.TextSecondary)
                        ActionRow(strings.callHelp.leave, Icons.Outlined.PhoneInTalk, CsColors.Accent) {
                            onClose()
                            activity?.moveTaskToBack(true)
                        }
                    }
                    if (onCheckIn != null) {
                        ActionRow(remember(strings) { CheckInStrings(strings) }.title, Icons.Outlined.People,
                            CsColors.CatLoanLottery, onClick = onCheckIn)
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
    Text(s.choose, Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.titleMedium)
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(Exposure.MONEY to s.moneySent, Exposure.SCREEN to s.screen, Exposure.SECRET to s.secret)
            .forEach { (item, label) ->
                val checked = item in selected
                FilterChip(
                    selected = checked,
                    onClick = { update(if (checked) selected - item else selected + item) },
                    label = { Text(label, Modifier.padding(vertical = 10.dp)) },
                    leadingIcon = {
                        Icon(if (checked) Icons.Outlined.CheckCircle else Icons.Outlined.AddCircleOutline,
                            null, Modifier.size(19.dp))
                    },
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.heightIn(min = 48.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = CsColors.Surface, labelColor = CsColors.TextPrimary,
                        iconColor = CsColors.TextSecondary, selectedContainerColor = CsColors.Accent,
                        selectedLabelColor = CsColors.OnAccent, selectedLeadingIconColor = CsColors.OnAccent
                    )
                )
            }
    }
    val skip = selected.isEmpty()
    if (skip || Exposure.SCREEN in selected) Guidance(s.disconnect)
    if (skip || Exposure.MONEY in selected) {
        Text(s.dialHint, color = CsColors.TextSecondary, style = MaterialTheme.typography.bodyMedium)
        External(s.dial, HelpDestination.DIAL, open)
        BankHelp(open)
    }
    if (skip || Exposure.SECRET in selected) Detail(Icons.Outlined.Lock, s.secure)
    if (!skip && Exposure.MONEY !in selected) {
        GlowButton(s.loss, { update(selected + Exposure.MONEY) }, icon = Icons.Outlined.AccountBalance)
    }
    if (skip || Exposure.MONEY in selected) Detail(Icons.Outlined.Description, s.evidence)
    External(s.report, HelpDestination.CYBERCRIME, open)
    if (skip) SuspiciousCommunication(open)
}

@Composable
private fun SuspiciousCommunication(open: (HelpDestination) -> Boolean) {
    HorizontalDivider()
    Detail(Icons.Outlined.Sms, LocalStrings.current.help.suspicious)
    External("Chakshu · Sanchar Saathi", HelpDestination.SANCHAR_SAATHI, open)
}

@Composable
private fun BankHelp(open: (HelpDestination) -> Boolean) {
    val s = LocalStrings.current.help
    var expanded by remember { mutableStateOf(false) }
    val rotation by animateFloatAsState(if (expanded) 180f else 0f, label = "Bank details")
    Column(Modifier.fillMaxWidth().glassPanel()) {
        Row(Modifier.fillMaxWidth().semantics {
            if (expanded) collapse { expanded = false; true } else expand { expanded = true; true }
        }.clickable(role = Role.Button) { expanded = !expanded }.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconTile(Icons.Outlined.AccountBalance)
            Text(s.bank, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Icon(Icons.Outlined.ExpandMore, null, Modifier.rotate(rotation), tint = CsColors.TextMuted)
        }
        if (expanded) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                HorizontalDivider()
                Text(s.bankSteps)
                Text(s.avoid, color = CsColors.Warn)
                External(s.directory, HelpDestination.SANCHAR_SAATHI, open)
            }
        }
    }
}

@Composable
private fun External(label: String, destination: HelpDestination, open: (HelpDestination) -> Boolean) {
    val s = LocalStrings.current.help
    val dial = destination == HelpDestination.DIAL
    var failed by remember(destination) { mutableStateOf(false) }
    val launch = { failed = !open(destination) }
    if (dial) {
        GlowButton(label, launch, icon = Icons.Outlined.Phone)
    } else {
        ActionRow(label, Icons.Outlined.Language, CsColors.Accent,
            trailing = Icons.AutoMirrored.Outlined.OpenInNew, onClick = launch)
    }
    if (failed) Guidance(if (dial) s.noDialler else s.noBrowser + " " + destination.address)
}

@Composable
private fun Detail(icon: ImageVector, text: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, null, Modifier.padding(top = 2.dp).size(21.dp), CsColors.Accent)
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun Guidance(text: String) {
    Alert(CsColors.WarnContainer, CsColors.Warn, icon = Icons.Outlined.WarningAmber) {
        Text(text, style = MaterialTheme.typography.titleMedium)
    }
}
