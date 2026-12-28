package com.example.scamcallmonitor.ui.awareness

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.scamcallmonitor.R
import com.example.scamcallmonitor.history.IncidentCategory
import com.example.scamcallmonitor.ui.*
import com.example.scamcallmonitor.ui.help.HelpDestination
import com.example.scamcallmonitor.ui.help.help
import com.example.scamcallmonitor.ui.history.hue
import com.example.scamcallmonitor.ui.practice.PracticeEntry
import com.example.scamcallmonitor.ui.suiss.Collapsible
import com.example.scamcallmonitor.ui.suiss.CollapsibleContent
import com.example.scamcallmonitor.ui.suiss.CollapsibleTrigger
import java.time.LocalDate

@Composable
fun TipsScreen(onPractice: () -> Unit) {
    val s = LocalStrings.current
    var section by rememberSaveable { mutableIntStateOf(0) }
    val labels = listOf(
        s.localized("Basics", "ज़रूरी बातें", "मूलभूत माहिती", "Basics"),
        s.localized("Scam types", "धोखे के प्रकार", "फसवणुकीचे प्रकार", "Scam types"),
        s.getHelp
    )
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        ScreenTitle(s.tipsTitle, s.tipsSubtitle)
        GlassSegments(labels, section) { section = it }
        when (section) {
            0 -> Basics(onPractice)
            1 -> ScamGuides()
            else -> ReportingOptions()
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun Basics(onPractice: () -> Unit) {
    val s = LocalStrings.current
    val rules = remember(s.language) { AwarenessContent.rules(s.language) }
    val tip = rules[LocalDate.now().dayOfYear % rules.size]
    BoxWithConstraints(Modifier.fillMaxWidth().glassPanel(CsColors.Accent, 28.dp)) {
        val showArt = LocalDensity.current.fontScale <= 1.2f && maxWidth >= 306.dp
        val artWidth = (maxWidth * .32f).coerceAtMost(134.dp)
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = if (showArt) 8.dp else 20.dp,
            top = 20.dp, bottom = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(s.tipOfDay, Modifier.semantics { heading() }, style = MaterialTheme.typography.labelLarge,
                    color = CsColors.Accent)
                Text(tip, style = MaterialTheme.typography.titleLarge, fontSize = 20.sp, lineHeight = 27.sp)
            }
            if (showArt) {
                Image(painterResource(R.drawable.practice_bulb), null, Modifier.width(artWidth).aspectRatio(8f / 9f))
            }
        }
    }
    PracticeEntry(onPractice)
    Section(s.goldenRules) {
        Column(Modifier.fillMaxWidth().glassPanel().padding(horizontal = 16.dp, vertical = 4.dp)) {
            rules.forEachIndexed { index, rule ->
                if (index > 0) HorizontalDivider(Modifier.padding(start = 40.dp), color = CsColors.Divider)
                Row(Modifier.padding(vertical = 14.dp).semantics(mergeDescendants = true) {},
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.sizeIn(minWidth = 28.dp, minHeight = 28.dp)
                        .background(CsColors.AccentContainer, CircleShape).padding(2.dp),
                        contentAlignment = Alignment.Center) {
                        Text("${index + 1}", style = MaterialTheme.typography.labelLarge, color = CsColors.Accent)
                    }
                    Text(rule, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
    Section(s.localized("Sample scenarios", "उदाहरण", "उदाहरणे", "Misaalein")) {
        Sample(s.demoCourierTitle, s.demoCourierSub, s.help.delivery, Icons.Outlined.LocalShipping)
        Sample(s.demoKycTitle, s.demoKycSub, s.help.bankSteps, Icons.Outlined.AccountBalance)
    }
    LatestNewsSection()
}

private fun IncidentCategory.symbol() = when (this) {
    IncidentCategory.FAKE_POLICE -> Icons.Outlined.LocalPolice
    IncidentCategory.COURIER -> Icons.Outlined.LocalShipping
    IncidentCategory.BANK_KYC -> Icons.Outlined.AccountBalance
    IncidentCategory.LOAN_LOTTERY -> Icons.Outlined.Redeem
    IncidentCategory.JOB_TASK -> Icons.Outlined.WorkOutline
    IncidentCategory.INVESTMENT -> Icons.AutoMirrored.Outlined.TrendingUp
    IncidentCategory.OTP_DURING_CALL -> Icons.Outlined.Password
    IncidentCategory.OTHER -> Icons.Outlined.Info
}

@Composable
private fun ScamGuides() {
    val s = LocalStrings.current
    val guides = remember(s.language) { AwarenessContent.guides(s.language) }
    var expanded by rememberSaveable { mutableStateOf<IncidentCategory?>(null) }
    Section(s.knowTheScams) {
        guides.forEach { guide ->
            val hue = guide.category.hue()
            val open = expanded == guide.category
            Collapsible(open, { expanded = if (it) guide.category else null },
                Modifier.fillMaxWidth().glassPanel(hue, 22.dp)) {
                val rotation by animateFloatAsState(if (open) 180f else 0f, label = "Guide disclosure")
                CollapsibleTrigger(Modifier.fillMaxWidth().heightIn(min = 64.dp)) {
                    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        IconTile(guide.category.symbol(), hue)
                        Text(guide.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        Icon(Icons.Outlined.ExpandMore, null, Modifier.rotate(rotation), tint = CsColors.TextSecondary)
                    }
                }
                CollapsibleContent {
                    GuideDetails(guide, hue)
                }
            }
        }
    }
}

@Composable
private fun GuideDetails(guide: ScamGuide, hue: Color) {
    val s = LocalStrings.current
    val reveal = remember { BringIntoViewRequester() }
    LaunchedEffect(Unit) { reveal.bringIntoView() }
    Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        HorizontalDivider(color = CsColors.Divider)
        Text(guide.howItWorks, Modifier.bringIntoViewRequester(reveal), color = CsColors.TextSecondary)
        Text(s.signsLabel, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        guide.signs.forEach { sign ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Spacer(Modifier.padding(top = 9.dp).size(6.dp).background(hue, CircleShape))
                Text(sign, color = CsColors.TextSecondary)
            }
        }
        Column(Modifier.fillMaxWidth().background(CsColors.SafeContainer, RoundedCornerShape(16.dp))
            .padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(s.whatToDo, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium,
                color = CsColors.Safe)
            Text(guide.whatToDo)
        }
    }
}

@Composable
private fun ReportingOptions() {
    val s = LocalStrings.current
    val context = LocalContext.current
    var failed by remember { mutableStateOf<HelpDestination?>(null) }
    fun open(destination: HelpDestination) {
        failed = if (destination.open(context)) null else destination
    }

    Column(Modifier.fillMaxWidth().glassPanel().padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionTitle(s.help.subtitle, Icons.Outlined.SupportAgent)
        Text(s.getHelpSub)
        GlowButton(s.reportCall1930, { open(HelpDestination.DIAL) }, icon = Icons.Outlined.Call)
        Text(s.help.dialHint, style = MaterialTheme.typography.bodyMedium, color = CsColors.TextSecondary)
    }
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        ActionRow(s.reportOnline, Icons.Outlined.Language, CsColors.Accent, index = 0, count = 2,
            trailing = Icons.AutoMirrored.Outlined.OpenInNew) { open(HelpDestination.CYBERCRIME) }
        ActionRow(s.reportChakshu, Icons.Outlined.ReportProblem, CsColors.CatOtpDuringCall, index = 1, count = 2,
            trailing = Icons.AutoMirrored.Outlined.OpenInNew) { open(HelpDestination.SANCHAR_SAATHI) }
    }
    failed?.let { destination ->
        val message = if (destination == HelpDestination.DIAL) s.help.noDialler
            else s.help.noBrowser + " " + destination.address
        val reveal = remember { BringIntoViewRequester() }
        LaunchedEffect(destination) { reveal.bringIntoView() }
        Text(message, Modifier.bringIntoViewRequester(reveal).semantics { liveRegion = LiveRegionMode.Polite },
            color = CsColors.Warn)
    }
    Text(s.help.privacy, color = CsColors.TextSecondary, style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(start = 4.dp, top = 4.dp).semantics { heading() })
        content()
    }
}

@Composable
private fun Sample(title: String, scenario: String, response: String, icon: ImageVector) {
    Column(Modifier.fillMaxWidth().glassPanel().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionTitle(title, icon)
        Text(scenario, color = CsColors.TextSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Outlined.VerifiedUser, null, Modifier.size(20.dp), tint = CsColors.Safe)
            Text(response, style = MaterialTheme.typography.bodyLarge)
        }
    }
}
