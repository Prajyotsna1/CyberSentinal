package com.example.scamcallmonitor.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.scamcallmonitor.BuildConfig
import com.example.scamcallmonitor.R
import com.example.scamcallmonitor.ui.settings.CallProtectionRows
import kotlin.math.cos
import kotlin.math.sin

@Composable
internal fun ShieldArt(modifier: Modifier) {
    val night = CsColors.dark
    Image(painterResource(R.drawable.sentinel_crystal), null, modifier.drawWithCache {
        val radius = size.minDimension / 2
        val center = Offset(size.width / 2, size.height / 2)
        val gold = if (night) Color(0xFFFFB025) else Color(0xFFFF970F)
        val halo = Brush.radialGradient(listOf(gold.copy(.6f), gold.copy(0f)), center, radius * 1.66f)
        val rim = Brush.linearGradient(listOf(gold.copy(.06f), Color.White.copy(.35f), gold.copy(.13f)))
        val line = Stroke(.7.dp.toPx())
        val glints = listOf(-.81f, .48f, 2.34f).map {
            center + Offset(cos(it), sin(it)) * (radius * 1.18f)
        }
        onDrawBehind {
            drawCircle(halo, radius * 1.66f)
            drawCircle(rim, radius * 1.04f, style = line)
            drawCircle(rim, radius * 1.18f, style = line)
            for (point in glints) {
                drawCircle(gold.copy(.22f), 5.dp.toPx(), point)
                drawCircle(Color(0xFFFFEDB0), 1.75.dp.toPx(), point)
            }
        }
    }.padding(6.dp))
}

@Composable
internal fun ProtectionDashboard(onCallSetup: () -> Unit) {
    val s = LocalStrings.current
    val c = CsColors
    // Guard and Connected can report several independent setup states.
    val detailedStatus = BuildConfig.FLAVOR == "guard" || BuildConfig.FLAVOR == "connected" ||
        (BuildConfig.FLAVOR == "pilot" && BuildConfig.APPLICATION_ID.endsWith(".device"))
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val compact = LocalDensity.current.fontScale > 1.32f || maxWidth < 286.dp
        val art = if (compact) 0.dp else (maxWidth * .445f).coerceAtMost(184.dp)
        if (!compact) {
            ShieldArt(Modifier.align(Alignment.CenterEnd).size(art))
        }
        Column(Modifier.align(Alignment.CenterStart).fillMaxWidth()
            .heightIn(min = art + 10.dp).padding(start = 4.dp, end = art, top = 10.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(11.dp, Alignment.CenterVertically)) {
            val capsule = RoundedCornerShape(24.dp)
            Row(Modifier.background(c.Surface.copy(.54f), capsule)
                .border(1.dp, Color.White.copy(if (c.dark) .22f else .7f), capsule)
                .padding(horizontal = 11.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Outlined.Lock, null, Modifier.size(15.dp), tint = c.Accent)
                Text(s.localized("Offline checks", "ऑफ़लाइन जाँच", "ऑफलाइन तपासणी", "Offline check"),
                    color = c.Accent, style = MaterialTheme.typography.labelMedium)
            }
            Text(s.localized("Messages and UPI ready", "मैसेज और UPI तैयार", "संदेश आणि UPI तयार", "Message aur UPI taiyaar"),
                Modifier.semantics { heading() }, color = c.TextPrimary,
                style = MaterialTheme.typography.headlineLarge.copy(lineBreak = LineBreak.Heading),
                fontSize = if (this@BoxWithConstraints.maxWidth < 334.dp) 25.sp else 30.sp, lineHeight = if (this@BoxWithConstraints.maxWidth < 334.dp) 31.sp else 36.sp)
            if (!detailedStatus) CallProtectionRows()
        }
    }
    if (detailedStatus) {
        Column(Modifier.fillMaxWidth().glassPanel().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            CallProtectionRows()
            OutlinedButton(onClick = onCallSetup, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Outlined.Settings, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(s.localized("Call setup", "कॉल सेटअप", "कॉल सेटअप", "Call setup"))
            }
        }
    }
}

@Composable
internal fun ProtectionLine(label: String, detail: String, ready: Boolean) {
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(if (ready) Icons.Outlined.CheckCircle else Icons.Outlined.Info, null,
            Modifier.size(16.dp), tint = if (ready) CsColors.Safe else CsColors.TextMuted)
        Text("$label · $detail", style = MaterialTheme.typography.bodySmall, color = CsColors.TextSecondary)
    }
}

@Composable
internal fun ManualCallLine() {
    val s = LocalStrings.current
    Text(s.localized("SIM calls · Manual help only", "सिम कॉल · सिर्फ़ मैन्युअल मदद",
        "सिम कॉल · फक्त मॅन्युअल मदत", "SIM calls · Sirf manual madad"),
        style = MaterialTheme.typography.bodySmall, color = CsColors.TextSecondary)
}
