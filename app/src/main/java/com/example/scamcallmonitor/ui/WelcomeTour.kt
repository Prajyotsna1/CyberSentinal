package com.example.scamcallmonitor.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.edit
import com.example.scamcallmonitor.R
import com.example.scamcallmonitor.ui.suiss.Collapsible
import com.example.scamcallmonitor.ui.suiss.CollapsibleContent
import com.example.scamcallmonitor.ui.suiss.CollapsibleTrigger

private const val TOUR_DONE = "welcome_complete"
private const val STEPS = 4

/** The marker is independent of the versioned consent for call features. */
@Composable
internal fun FirstLaunch(
    access: @Composable () -> Unit,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember(context) { context.displayPrefs() }
    var done by remember { mutableStateOf(prefs.getBoolean(TOUR_DONE, false)) }
    if (done) content() else WelcomeTour(access) {
        prefs.edit { putBoolean(TOUR_DONE, true) }
        done = true
    }
}

@Composable
internal fun TourEntry() {
    val s = LocalStrings.current
    var open by rememberSaveable { mutableStateOf(false) }
    ActionRow(s.localized("Replay the tour", "परिचय फिर से देखें", "परिचय पुन्हा पाहा", "Tour dobara dekhein"),
        Icons.Outlined.PlayCircleOutline, CsColors.Accent, onClick = { open = true })
    // Replaying explains the features without repeating any permission requests.
    if (open) Dialog(onDismissRequest = { open = false },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        WelcomeTour { open = false }
    }
}

@Composable
internal fun WelcomeTour(access: @Composable () -> Unit = {}, finish: () -> Unit) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    val s = LocalStrings.current
    val c = CsColors
    val last = step == STEPS - 1
    fun back() { step = (step - 1).coerceAtLeast(0) }
    BackHandler(step > 0, ::back)
    Box(Modifier.fillMaxSize().sentinelBackdrop(step).safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
        BoxWithConstraints(Modifier.widthIn(max = 520.dp).fillMaxSize().padding(horizontal = 22.dp)) {
            val art = minOf(maxWidth, maxHeight * .39f).coerceIn(172.dp, 324.dp)
            val small = maxWidth < 330.dp || LocalDensity.current.fontScale > 1.24f
            val scroll = key(step) { rememberScrollState() }
            Column(Modifier.fillMaxSize().padding(bottom = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(top = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween) {
                    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                        itemVerticalAlignment = Alignment.CenterVertically) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Image(painterResource(R.drawable.sentinel_crystal), null, Modifier.size(30.dp))
                            Text("CyberSentinel", style = if (small) MaterialTheme.typography.titleMedium
                                else MaterialTheme.typography.titleLarge)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            LanguageSwitch(compact = true, iconOnly = small)
                            if (!last) TextButton(finish, Modifier.heightIn(min = 48.dp).testTag("tour-skip")) {
                                Text(s.onbSkip, color = c.TextPrimary)
                            }
                        }
                    }

                    AnimatedContent(step, transitionSpec = {
                        val direction = if (targetState > initialState) 1 else -1
                        (slideInHorizontally(tween(320)) { direction * it / 5 } + fadeIn(tween(240, 60))) togetherWith
                            (slideOutHorizontally(tween(210)) { -direction * it / 6 } + fadeOut(tween(140)))
                    }, label = "Tour step", contentAlignment = Alignment.Center) { page ->
                        val copy = remember(s) { TourCopy(s) }
                        Column(Modifier.fillMaxWidth().padding(vertical = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            when (page) {
                                0 -> LaunchFilm(Modifier.size(art))
                                1, 2 -> CheckExample(page == 2, copy, Modifier.heightIn(min = art * .85f))
                                else -> ShieldArt(Modifier.size(minOf(art * .68f, 166.dp)))
                            }
                            val heading = buildAnnotatedString {
                                append(copy.titles[page])
                                if (page == 0) {
                                    val start = copy.titles[page].indexOf(copy.emphasis)
                                    if (start >= 0) addStyle(SpanStyle(color = c.Accent), start, start + copy.emphasis.length)
                                }
                            }
                            Text(heading, Modifier.padding(top = 8.dp).semantics {
                                heading()
                                liveRegion = LiveRegionMode.Polite
                            }, style = (if (small) MaterialTheme.typography.headlineMedium
                                else MaterialTheme.typography.displaySmall).copy(lineBreak = LineBreak.Heading),
                                textAlign = TextAlign.Center)
                            Text(copy.notes[page], Modifier.widthIn(max = 372.dp), style = MaterialTheme.typography.bodyLarge,
                                color = c.TextSecondary, textAlign = TextAlign.Center)
                            if (page == STEPS - 1) access()
                        }
                    }
                    Spacer(Modifier.height(0.dp))
                }

                Column(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(22.dp)) {
                    Row(Modifier.semantics {
                        progressBarRangeInfo = ProgressBarRangeInfo((step + 1).toFloat(), 1f..STEPS.toFloat(), STEPS - 2)
                    }, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        repeat(STEPS) { n ->
                            val w by androidx.compose.animation.core.animateDpAsState(
                                if (n == step) 28.dp else 7.dp, label = "Page indicator")
                            Spacer(Modifier.size(w, 7.dp).background(
                                if (n == step) c.Accent else c.Outline.copy(.38f), CircleShape))
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (step > 0) {
                            OutlinedIconButton(::back, Modifier.size(54.dp)) {
                                Icon(Icons.AutoMirrored.Outlined.ArrowBack, s.back)
                            }
                        }
                        val label = when {
                            last -> s.localized("Finish", "पूरा करें", "पूर्ण करा", "Finish")
                            step == 0 -> s.localized("Get started", "शुरू करें", "सुरू करा", "Shuru karein")
                            else -> s.onbNext
                        }
                        GlowButton(label, { if (last) finish() else step = (step + 1).coerceAtMost(STEPS - 1) },
                            Modifier.weight(1f).testTag("tour-next"),
                            icon = if (last) Icons.Outlined.Check else Icons.AutoMirrored.Outlined.ArrowForward)
                    }
                }
            }
        }
    }
}

@Composable
internal fun OptionalAccess(label: String, content: @Composable () -> Unit) {
    val s = LocalStrings.current
    val c = CsColors
    var expanded by rememberSaveable { mutableStateOf(false) }
    Collapsible(expanded, { expanded = it }, Modifier.fillMaxWidth()) {
        CollapsibleTrigger(Modifier.fillMaxWidth().glassPanel().padding(16.dp).testTag("tour-access")) {
            IconTile(Icons.Outlined.PhoneInTalk)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(label, style = MaterialTheme.typography.titleMedium)
                Text(s.localized("Optional · Also in System", "वैकल्पिक · सिस्टम में भी उपलब्ध",
                    "ऐच्छिक · सिस्टममध्येही उपलब्ध", "Optional · System mein bhi hai"),
                    style = MaterialTheme.typography.bodySmall, color = c.TextSecondary)
            }
            Icon(if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null, tint = c.Accent)
        }
        CollapsibleContent(Modifier.padding(top = 8.dp)) { content() }
    }
}

internal class TourCopy(s: AppStrings) {
    val emphasis = s.localized("scam shield", "बचाव", "फसवणूक", "Scam")
    val titles = listOf(
        s.localized("Your personal scam shield", "धोखाधड़ी से बचाव में आपका साथी", "फसवणूक टाळण्यासाठी तुमचा साथी", "Scam se bachne ka saathi"),
        s.localized("Spot a risky request", "संदिग्ध माँग पहचानें", "संशयास्पद मागणी ओळखा", "Risky request pehchaanein"),
        s.localized("Check before you pay", "पैसे भेजने से पहले जाँचें", "पैसे पाठवण्याआधी तपासा", "Payment se pehle check karein"),
        s.localized("You control access", "अनुमति आपके हाथ में", "परवानगी तुमच्या हातात", "Permission aapke haath mein")
    )
    val notes = listOf(
        s.localized("Check a message or UPI request on your phone. If a caller pressures you, open Help now.",
            "अपने फ़ोन पर मैसेज या UPI अनुरोध जाँचें। कॉलर दबाव डाले तो अभी मदद लें पर टैप करें।",
            "फोनवर संदेश किंवा UPI विनंती तपासा. कॉलवर दबाव आल्यास आत्ता मदत घ्या वर टॅप करा.",
            "Phone par message ya UPI request check karein. Caller pressure daale toh Abhi madad lein par tap karein."),
        s.localized("Paste a message or type what you heard. Tap Check to see which words raised a warning and what to do next.",
            "मैसेज पेस्ट करें या सुनी हुई बात लिखें। जाँचें दबाकर खतरे के संकेत और अगले कदम देखें।",
            "संदेश पेस्ट करा किंवा ऐकलेले शब्द लिहा. तपासा दाबून धोक्याचे संकेत आणि पुढील पावले पाहा.",
            "Message paste karein ya caller ki baat likhein. Check karein par tap karke wajah aur agla kadam dekhein."),
        s.localized("Paste a UPI link or choose a QR image. Review the amount and who will receive it before you approve any payment.",
            "UPI लिंक पेस्ट करें या QR की तस्वीर चुनें। भुगतान से पहले रकम और पाने वाले की जाँच करें।",
            "UPI लिंक पेस्ट करा किंवा QR चे चित्र निवडा. पैसे पाठवण्याआधी रक्कम आणि ते कोणाला मिळतील हे तपासा.",
            "UPI link paste karein ya QR image chunein. Payment se pehle amount aur paise kise milenge woh check karein."),
        s.localized("Manual checks work offline without extra permissions. You choose each message or file to check.",
            "खुद जाँच करने के लिए इंटरनेट या अलग अनुमति नहीं चाहिए। हर मैसेज या फ़ाइल आप चुनते हैं।",
            "स्वतः तपासण्यासाठी इंटरनेट किंवा वेगळी परवानगी लागत नाही. प्रत्येक संदेश किंवा फाइल तुम्ही निवडता.",
            "Manual check offline chalta hai, bina extra permission ke. Har message ya file aap chunte hain.")
    )
    val sample = s.localized("Example", "उदाहरण", "उदाहरण", "Example")
    val message = s.localized("“Tell me your OTP right now.”", "“अभी अपना OTP बताओ।”", "“लगेच तुमचा OTP सांगा.”", "“Abhi apna OTP batao.”")
    val warning = s.localized("Keep your OTP private", "OTP किसी को न बताएँ", "OTP कोणालाही सांगू नका", "OTP private rakhein")
    val payment = s.localized("UPI request", "UPI अनुरोध", "UPI विनंती", "UPI request")
    val review = s.localized("Verify the recipient", "पाने वाले की जाँच करें", "पैसे कोणाला जातील ते तपासा", "Recipient verify karein")
}
