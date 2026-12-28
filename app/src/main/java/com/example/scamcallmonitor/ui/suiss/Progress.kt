// Adapted from https://suiss.app/ui/r/kotlin-suiss/progress.json
// Copyright (c) 2026 ademceper. MIT license in THIRD_PARTY_NOTICES.md.
package com.example.scamcallmonitor.ui.suiss

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

@Composable
internal fun Progress(
    value: Float,
    modifier: Modifier = Modifier,
    max: Float = 100f,
    label: String? = null,
    showValue: Boolean = false,
) {
    require(max > 0f)
    val colors = MaterialTheme.colorScheme
    val fraction = (value / max).coerceIn(0f, 1f)
    val animated by animateFloatAsState(
        targetValue = fraction,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 100f),
        label = "progress",
    )
    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                progressBarRangeInfo = ProgressBarRangeInfo(value.coerceIn(0f, max), 0f..max)
            },
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (label != null || showValue) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (label != null) {
                    BasicText(label, style = MaterialTheme.typography.bodyMedium.copy(color = colors.onSurface))
                }
                Spacer(Modifier.weight(1f))
                if (showValue) {
                    BasicText(
                        "${(fraction * 100).roundToInt()}%",
                        style = MaterialTheme.typography.bodyMedium.copy(color = colors.onSurfaceVariant, fontFeatureSettings = "tnum"),
                    )
                }
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(CircleShape)
                .background(colors.surfaceContainerHighest),
        ) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(animated.coerceIn(0f, 1f))
                    .clip(CircleShape)
                    .background(colors.primary),
            )
        }
    }
}
