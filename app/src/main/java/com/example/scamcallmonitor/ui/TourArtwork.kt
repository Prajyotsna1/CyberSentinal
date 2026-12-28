package com.example.scamcallmonitor.ui

import android.animation.ValueAnimator
import android.graphics.ImageDecoder
import android.graphics.drawable.Animatable2
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.widget.ImageView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.example.scamcallmonitor.R
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Run once, without a network, audio focus or a video surface. Keep the static crest on decode failure. */
@Composable
internal fun LaunchFilm(modifier: Modifier) {
    val s = LocalStrings.current
    val resources = LocalResources.current
    var playing by remember { mutableStateOf(ValueAnimator.areAnimatorsEnabled()) }
    var resumed by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        resumed = true
        onPauseOrDispose { resumed = false }
    }
    val movie by produceState<AnimatedImageDrawable?>(null, playing, resumed) {
        value = null
        if (playing && resumed) {
            value = withContext(Dispatchers.IO) {
                try {
                    ImageDecoder.decodeDrawable(ImageDecoder.createSource(resources, R.drawable.sentinel_intro))
                        as? AnimatedImageDrawable
                } catch (_: IOException) { null }
            }
            if (value == null) playing = false
        }
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        ShieldArt(Modifier.fillMaxSize(.78f))
        val animation = movie
        if (animation != null && playing && resumed) {
            AndroidView(factory = { context ->
                ImageView(context).apply {
                    importantForAccessibility = ImageView.IMPORTANT_FOR_ACCESSIBILITY_NO
                    setImageDrawable(animation)
                    animation.repeatCount = 0
                    animation.registerAnimationCallback(object : Animatable2.AnimationCallback() {
                        override fun onAnimationEnd(drawable: Drawable?) { playing = false }
                    })
                    animation.start()
                }
            }, modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(23)), onRelease = {
                animation.clearAnimationCallbacks()
                animation.stop()
                it.setImageDrawable(null)
            })
        }
        if (ValueAnimator.areAnimatorsEnabled()) {
            IconButton({ playing = !playing }, Modifier.align(Alignment.BottomEnd)
                .background(Color.Black.copy(.68f), CircleShape)) {
                Icon(if (playing) Icons.Outlined.Stop else Icons.Outlined.Replay,
                    if (playing) s.localized("Stop intro", "परिचय रोकें", "परिचय थांबवा", "Intro rokein")
                    else s.localized("Replay intro", "परिचय फिर से चलाएँ", "परिचय पुन्हा चालवा", "Intro dobara dekhein"),
                    tint = Color.White)
            }
        }
    }
}

@Composable
internal fun CheckExample(payment: Boolean, copy: TourCopy, modifier: Modifier) {
    val c = CsColors
    val rise = remember { Animatable(0f) }
    LaunchedEffect(Unit) { rise.animateTo(1f, tween(520, 230)) }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = 360.dp).fillMaxWidth().glassPanel(radius = 30.dp, vivid = true).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)) {
            val largeText = LocalDensity.current.fontScale > 1.3f
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(copy.sample, style = MaterialTheme.typography.labelLarge, color = c.Accent)
                    if (payment && !largeText) {
                        Text(copy.payment, style = MaterialTheme.typography.titleMedium, color = c.TextSecondary)
                        Text("₹2,000", style = MaterialTheme.typography.displaySmall)
                    }
                }
                if (!largeText) ExampleBadge(payment)
            }
            if (payment && largeText) {
                Text(copy.payment, style = MaterialTheme.typography.titleMedium, color = c.TextSecondary)
                Text("₹2,000", style = MaterialTheme.typography.headlineLarge)
            }
            if (!payment) Text(copy.message, style = MaterialTheme.typography.headlineMedium)
            Box(Modifier.fillMaxWidth().height(3.dp).background(c.Divider, CircleShape)) {
                Spacer(Modifier.fillMaxWidth().fillMaxHeight().graphicsLayer {
                    scaleX = rise.value
                    transformOrigin = TransformOrigin(0f, .5f)
                }.background(c.Accent, CircleShape))
            }
            Row(Modifier.graphicsLayer {
                alpha = rise.value
                translationY = 12.dp.toPx() * (1f - rise.value)
            }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val tint = if (payment) c.Accent else c.Danger
                Icon(if (payment) Icons.Outlined.PersonSearch else Icons.Outlined.GppBad, null, tint = tint)
                Text(if (payment) copy.review else copy.warning, style = MaterialTheme.typography.titleMedium,
                    color = tint, textAlign = TextAlign.Start)
            }
        }
    }
}

@Composable
private fun ExampleBadge(payment: Boolean) {
    val shape = RoundedCornerShape(22.dp)
    val c = CsColors
    val stamp = if (payment) Icons.Outlined.QrCode2 else Icons.Outlined.Sms
    val rim = Brush.linearGradient(listOf(Color.White, Color(0x55FFBE2F), Color(0xFFFFF1BC)))
    val fill = Brush.linearGradient(listOf(Color(0xFFFFF3BD), Color(0xFFFFD550), Color(0xFFFF910C)))
    Box(Modifier.size(88.dp).drawWithCache {
        val glow = Brush.radialGradient(listOf(Color(0x75FFAB14), Color.Transparent),
            Offset(size.width / 2, size.height / 2), size.width)
        onDrawBehind { drawCircle(glow, size.width) }
    }, contentAlignment = Alignment.Center) {
        Box(Modifier.size(72.dp).rotate(-12f).background(c.Accent.copy(.22f), shape).border(1.dp, rim, shape))
        Box(Modifier.rotate(10f).size(68.dp).background(fill, shape).border(1.5.dp, rim, shape),
            contentAlignment = Alignment.Center) {
            Icon(stamp, null, Modifier.size(42.dp), tint = c.ButtonInk)
        }
    }
}
