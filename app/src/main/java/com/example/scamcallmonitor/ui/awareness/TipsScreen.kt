/*
 * CyberSentinel: Tips tab - scam awareness.
 *
 * Tip of the day -> 5 golden rules -> one folder card per scam type (tap to expand: warning
 * signs + what to do) -> Get help (1930, cybercrime.gov.in, Sanchar Saathi / Chakshu).
 * Same Saffron tokens and scam-type colours as Call logs.
 */

package com.example.scamcallmonitor.ui.awareness

import com.example.scamcallmonitor.ui.help.HelpDestination
import com.example.scamcallmonitor.ui.help.help
import androidx.compose.foundation.layout.heightIn
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.ReportProblem
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.scamcallmonitor.ui.AppLanguageState
import com.example.scamcallmonitor.ui.AppStrings
import com.example.scamcallmonitor.ui.CsColors
import com.example.scamcallmonitor.ui.LocalStrings
import com.example.scamcallmonitor.ui.history.FolderSurface
import com.example.scamcallmonitor.ui.history.hue
import com.example.scamcallmonitor.ui.label
import com.example.scamcallmonitor.ui.practice.PracticeEntry
import java.time.LocalDate

@Composable
fun TipsScreen(onPractice: () -> Unit) {
    val s = LocalStrings.current
    val context = LocalContext.current
    fun open(destination: HelpDestination) {
        if (!destination.open(context)) {
            val message = if (destination == HelpDestination.DIAL) s.help.noDialler
                else s.help.noBrowser + " " + destination.address
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }
    }
    val language by AppLanguageState.language.collectAsState()
    val rules = remember(language) { AwarenessContent.rules(language) }
    val guides = remember(language) { AwarenessContent.guides(language) }
    var expanded by rememberSaveable { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Column {
            Text(s.tipsTitle, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = CsColors.TextPrimary)
            Text(s.tipsSubtitle, fontSize = 13.sp, color = CsColors.TextSecondary)
        }

        PracticeEntry(onPractice)

        // --- Tip of the day (rotates daily through the rules) ---
        val tip = rules[LocalDate.now().dayOfYear % rules.size]
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(CsColors.Accent)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.Lightbulb, contentDescription = null, tint = CsColors.OnAccent, modifier = Modifier.size(18.dp))
                Text(s.tipOfDay, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = CsColors.OnAccent)
            }
            Text(tip, fontSize = 20.sp, lineHeight = 27.sp, fontWeight = FontWeight.Bold, color = CsColors.OnAccent)
        }

        // These are the two old sample topics, never incidents or saved checks.
        Section(when (s) {
            AppStrings.HI -> "उदाहरण"
            AppStrings.MR -> "उदाहरणे"
            AppStrings.HINGLISH -> "Misaalein"
            else -> "Sample scenarios"
        }) {
            Sample(s.demoCourierTitle, s.demoCourierSub, s.help.delivery)
            Sample(s.demoKycTitle, s.demoKycSub, s.help.bankSteps)
        }

        // --- Bundled safety bulletins ---
        LatestNewsSection()

        // --- Golden rules ---
        Section(s.goldenRules) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(CsColors.Surface)
                    .border(1.dp, CsColors.Outline, RoundedCornerShape(18.dp))
                    .padding(vertical = 6.dp)
            ) {
                rules.forEachIndexed { i, rule ->
                    if (i > 0) Box(Modifier.padding(start = 56.dp).fillMaxWidth().height(1.dp).background(CsColors.Divider))
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier.size(28.dp).clip(CircleShape).background(CsColors.AccentContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("${i + 1}", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = CsColors.Accent)
                        }
                        Text(rule, fontSize = 15.sp, lineHeight = 21.sp, color = CsColors.TextPrimary, modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        // --- Know the scams ---
        Section(s.knowTheScams) {
            guides.forEach { guide ->
                val key = guide.category.name
                val open = expanded == key
                val hue = guide.category.hue()
                FolderSurface(
                    hue = hue,
                    tabLabel = s.label(guide.category),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClickLabel = guide.title) { expanded = if (open) null else key },
                    glowStrength = 0.30f
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            guide.title,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = CsColors.TextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            if (open) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            contentDescription = null,
                            tint = CsColors.TextSecondary
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(guide.howItWorks, fontSize = 14.sp, lineHeight = 20.sp, color = CsColors.TextSecondary)

                    if (open) {
                        Spacer(Modifier.height(14.dp))
                        Text(s.signsLabel, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = CsColors.TextPrimary)
                        Spacer(Modifier.height(6.dp))
                        guide.signs.forEach { sign ->
                            Row(
                                modifier = Modifier.padding(vertical = 3.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(Modifier.padding(top = 7.dp).size(6.dp).clip(CircleShape).background(hue))
                                Text(sign, fontSize = 14.sp, lineHeight = 20.sp, color = CsColors.TextPrimary)
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(CsColors.SurfaceRaised)
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(s.whatToDo, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = hue)
                            Text(guide.whatToDo, fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold, color = CsColors.TextPrimary)
                        }
                    }
                }
            }
        }

        // --- Get help ---
        Section(s.getHelp) {
            Text(s.getHelpSub, fontSize = 14.sp, lineHeight = 20.sp, color = CsColors.TextSecondary)
            Button(
                onClick = { open(HelpDestination.DIAL) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = CsColors.Accent, contentColor = CsColors.OnAccent)
            ) { HelpLabel(Icons.Outlined.Call, s.reportCall1930) }
            HelpButton(Icons.Outlined.Language, s.reportOnline) {
                open(HelpDestination.CYBERCRIME)
            }
            HelpButton(Icons.Outlined.ReportProblem, s.reportChakshu) {
                open(HelpDestination.SANCHAR_SAATHI)
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            title,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.5.sp,
            color = CsColors.TextSecondary,
            modifier = Modifier.padding(start = 4.dp)
        )
        content()
    }
}

@Composable
private fun HelpButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, CsColors.Outline),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = CsColors.TextPrimary)
    ) { HelpLabel(icon, label) }
}

@Composable
private fun HelpLabel(icon: ImageVector, label: String) {
    Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
    Spacer(Modifier.width(10.dp))
    Text(label, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
}

@Composable
private fun Sample(title: String, scenario: String, response: String) {
    Column(Modifier.fillMaxWidth().background(CsColors.Surface, RoundedCornerShape(16.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, color = CsColors.Accent, fontWeight = FontWeight.Bold)
        Text(scenario, color = CsColors.TextPrimary)
        Text(response, color = CsColors.TextSecondary)
    }
}
