package com.example.scamcallmonitor.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.scamcallmonitor.lab.ExercisePanel

@Composable internal fun rememberCallPreview(): CallPreview? {
    val scope = rememberCoroutineScope()
    val panel = remember(scope) { ExercisePanel(scope) }
    DisposableEffect(panel) { onDispose { panel.stop() } }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { panel.stop() }
    return panel
}
