/*
 * CyberSentinel: welcome flow shown while logged out, before Register / Login.
 *   1. Choose language (Hindi / English / Marathi) - sets the app + spoken-warning language.
 *   2-4. Three swipeable intro screens, each with its own symbol colour:
 *        red = live scam alerts, blue = OTP guard, green = tips & latest news.
 * Design: "CyberSentinel Welcome Screens" canvas, page "E -> A flow".
 */

package com.example.scamcallmonitor.ui.auth

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Newspaper
import androidx.compose.material.icons.outlined.PhoneInTalk
import androidx.compose.material.icons.outlined.RssFeed
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.scamcallmonitor.alerts.AlertLanguage
import com.example.scamcallmonitor.ui.AppLanguageState
import com.example.scamcallmonitor.ui.CsColors
import com.example.scamcallmonitor.ui.LocalStrings
import kotlinx.coroutines.launch

// Per-swipe symbol colours (symbol, soft circle behind it).
private val StepRed = Color(0xFFF87171) to Color(0xFF3A1714)
private val StepBlue = Color(0xFF60A5FA) to Color(0xFF172A45)
private val StepGreen = Color(0xFF4ADE80) to Color(0xFF15291C)

/**
 * @param onFinish called with `true` to open Register, `false` to open Login.
 */
@Composable
fun WelcomeFlow(onFinish: (register: Boolean) -> Unit) {
    var onLanguage by rememberSaveable { mutableStateOf(true) }
    Box(Modifier.fillMaxSize().background(CsColors.Bg).safeDrawingPadding()) {
        if (onLanguage) {
            LanguageScreen(onContinue = { onLanguage = false }, onLogin = { onFinish(false) })
        } else {
            IntroPager(onBackToLanguage = { onLanguage = true }, onFinish = onFinish)
        }
    }
}

// ------------------------------------------------------------------------------------- language

@Composable
private fun LanguageScreen(onContinue: () -> Unit, onLogin: () -> Unit) {
    val s = LocalStrings.current
    val context = LocalContext.current
    val current by AppLanguageState.language.collectAsState()

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp).padding(top = 40.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Shield in a circle with a surface-coloured ring.
                Box(Modifier.size(116.dp).background(CsColors.Surface, CircleShape), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(88.dp).background(CsColors.AccentContainer, CircleShape), contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.Shield, null, tint = CsColors.Accent, modifier = Modifier.size(44.dp))
                    }
                }
                Text("CyberSentinel", fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, color = CsColors.TextPrimary)
                Text(s.onbTagline, fontSize = 16.sp, lineHeight = 24.sp, color = CsColors.TextSecondary, textAlign = TextAlign.Center)
            }

            Text(
                "अपनी भाषा चुनें · CHOOSE YOUR LANGUAGE",
                fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, color = CsColors.TextMuted
            )
            Column(Modifier.selectableGroup().padding(top = 0.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                listOf(
                    Triple(AlertLanguage.HINDI, "हिंदी", "Hindi"),
                    Triple(AlertLanguage.ENGLISH, "English", "अंग्रेज़ी"),
                    Triple(AlertLanguage.MARATHI, "मराठी", "Marathi")
                ).forEach { (lang, name, sample) ->
                    val on = lang == current
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 72.dp)
                            .background(if (on) CsColors.AccentContainer else CsColors.Surface, RoundedCornerShape(16.dp))
                            .border(if (on) 2.dp else 1.dp, if (on) CsColors.Accent else CsColors.Outline, RoundedCornerShape(16.dp))
                            .selectable(selected = on, role = Role.RadioButton) { AppLanguageState.set(context, lang) }
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(name, fontSize = 21.sp, fontWeight = FontWeight.Bold, color = CsColors.TextPrimary)
                            Text(sample, fontSize = 14.sp, color = CsColors.TextSecondary)
                        }
                        Box(
                            Modifier.size(24.dp).border(2.dp, if (on) CsColors.Accent else CsColors.TextMuted, CircleShape),
                            contentAlignment = Alignment.Center
                        ) { if (on) Box(Modifier.size(12.dp).background(CsColors.Accent, CircleShape)) }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CsColors.Surface, RoundedCornerShape(16.dp))
                    .border(1.dp, CsColors.Outline, RoundedCornerShape(16.dp))
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(Icons.AutoMirrored.Outlined.VolumeUp, null, tint = CsColors.Accent, modifier = Modifier.size(20.dp).padding(top = 2.dp))
                Text(s.onbVoiceNote, fontSize = 14.sp, lineHeight = 20.sp, color = CsColors.TextSecondary)
            }
        }

        PrimaryCta(s.onbContinue, onContinue)
        LoginLine(onLogin)
    }
}

// ------------------------------------------------------------------------------------- 3 swipes

private data class Intro(val icon: ImageVector, val colors: Pair<Color, Color>)

@Composable
private fun IntroPager(onBackToLanguage: () -> Unit, onFinish: (Boolean) -> Unit) {
    val s = LocalStrings.current
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState(pageCount = { 3 })
    val intros = listOf(
        Intro(Icons.Outlined.PhoneInTalk, StepRed),
        Intro(Icons.Outlined.Lock, StepBlue),
        Intro(Icons.Outlined.Newspaper, StepGreen)
    )

    BackHandler {
        if (pager.currentPage > 0) scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } else onBackToLanguage()
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp).padding(top = 28.dp, bottom = 32.dp)) {
        // Header: brand + Skip
        Row(
            modifier = Modifier.fillMaxWidth().height(48.dp).padding(top = 0.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Outlined.Shield, null, tint = CsColors.Accent, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp))
            Text("CyberSentinel", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = CsColors.TextPrimary, modifier = Modifier.weight(1f))
            TextButton(onClick = { onFinish(true) }) { Text(s.onbSkip, color = CsColors.TextSecondary, fontWeight = FontWeight.SemiBold, fontSize = 15.sp) }
        }

        HorizontalPager(state = pager, modifier = Modifier.fillMaxWidth().weight(1f)) { page ->
            val intro = intros[page]
            // Same fixed layout on every swipe so symbol, step label, title and text line up.
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(28.dp)
            ) {
                SymbolCircle(intro.icon, intro.colors)
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(s.onbStepOf(page + 1), fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp, color = CsColors.Accent)
                    Box(Modifier.fillMaxWidth().heightIn(min = 74.dp), contentAlignment = Alignment.Center) {
                        Text(
                            when (page) { 0 -> s.onbS1Title; 1 -> s.onbS2Title; else -> s.onbS3Title },
                            fontSize = 30.sp, lineHeight = 37.sp, fontWeight = FontWeight.ExtraBold,
                            color = CsColors.TextPrimary, textAlign = TextAlign.Center
                        )
                    }
                    Text(
                        when (page) { 0 -> s.onbS1Body; 1 -> s.onbS2Body; else -> s.onbS3Body },
                        modifier = Modifier.heightIn(min = 96.dp),
                        fontSize = 16.sp, lineHeight = 24.sp, color = CsColors.TextSecondary, textAlign = TextAlign.Center
                    )
                }
                when (page) {
                    0 -> Row(
                        modifier = Modifier
                            .background(CsColors.DangerContainer, RoundedCornerShape(12.dp))
                            .border(1.dp, CsColors.Danger, RoundedCornerShape(12.dp))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(Modifier.size(8.dp).background(CsColors.Danger, CircleShape))
                        Text(s.onbS1Chip, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = CsColors.TextPrimary)
                    }
                    1 -> Chip {
                        Text(
                            buildAnnotatedString {
                                append("SMS · OTP ")
                                withStyle(SpanStyle(color = CsColors.TextPrimary, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)) { append("4 8 2 9 1 7") }
                                append(" · ${s.onbS2ChipSuffix}")
                            },
                            fontSize = 14.sp, color = CsColors.TextSecondary
                        )
                    }
                    else -> Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        InfoRow(Icons.Outlined.Lightbulb, StepGreen.first, s.onbS3TipLabel, s.onbS3Tip)
                        InfoRow(Icons.Outlined.RssFeed, StepGreen.first, s.onbS3NewsLabel, s.onbS3News)
                    }
                }
            }
        }

        // Page dots
        Row(Modifier.fillMaxWidth().padding(vertical = 22.dp), horizontalArrangement = Arrangement.Center) {
            repeat(3) { i ->
                val on = i == pager.currentPage
                Box(
                    Modifier
                        .padding(horizontal = 4.dp)
                        .height(10.dp)
                        .width(if (on) 28.dp else 10.dp)
                        .background(if (on) CsColors.Accent else CsColors.Outline, RoundedCornerShape(5.dp))
                        .clickable { scope.launch { pager.animateScrollToPage(i) } }
                )
            }
        }

        val last = pager.currentPage == 2
        PrimaryCta(if (last) s.onbCreateAccount else s.onbNext) {
            if (last) onFinish(true) else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
        }
        Spacer(Modifier.height(4.dp))
        LoginLine { onFinish(false) }
    }
}

@Composable
private fun SymbolCircle(icon: ImageVector, colors: Pair<Color, Color>) {
    // 180dp coloured circle, 18dp surface ring, thin tinted outer edge.
    Box(Modifier.size(220.dp).background(colors.first.copy(alpha = 0.33f), CircleShape), contentAlignment = Alignment.Center) {
        Box(Modifier.size(216.dp).background(CsColors.Surface, CircleShape), contentAlignment = Alignment.Center) {
            Box(Modifier.size(180.dp).background(colors.second, CircleShape), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = colors.first, modifier = Modifier.size(90.dp))
            }
        }
    }
}

@Composable
private fun Chip(content: @Composable () -> Unit) {
    Box(
        Modifier
            .background(CsColors.Surface, RoundedCornerShape(12.dp))
            .border(1.dp, CsColors.Outline, RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) { content() }
}

@Composable
private fun InfoRow(icon: ImageVector, tint: Color, label: String, text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(CsColors.Surface, RoundedCornerShape(12.dp))
            .border(1.dp, CsColors.Outline, RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(color = CsColors.TextPrimary, fontWeight = FontWeight.Bold)) { append(label) }
                append(" $text")
            },
            fontSize = 14.sp, color = CsColors.TextSecondary
        )
    }
}

@Composable
private fun PrimaryCta(text: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().height(56.dp),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = CsColors.Accent, contentColor = CsColors.OnAccent)
    ) { Text(text, fontSize = 17.sp, fontWeight = FontWeight.Bold) }
}

@Composable
private fun LoginLine(onLogin: () -> Unit) {
    val s = LocalStrings.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Text(s.onbHaveAccount, fontSize = 15.sp, color = CsColors.TextSecondary)
        TextButton(onClick = onLogin) { Text(s.authLogin, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = CsColors.Accent) }
    }
}
