package com.example.scamcallmonitor

import android.app.Activity
import android.os.Build
import android.view.View
import android.view.WindowManager.LayoutParams.FLAG_SECURE
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.ui.platform.LocalView

/** Apply before the first frame. Never drop protection during tab changes or app switching. */
internal fun Activity.protectPrivateWindow() {
    window.addFlags(FLAG_SECURE)
    if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(false)
    window.decorView.excludeCapture()
}

private fun View.excludeCapture() {
    importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
    importantForContentCapture = View.IMPORTANT_FOR_CONTENT_CAPTURE_NO_EXCLUDE_DESCENDANTS
}

/** Dialogs have a separate view root. Keep editor internals out of saved instance state too. */
@Composable
internal fun PrivateEditor(content: @Composable () -> Unit) {
    val view = LocalView.current
    DisposableEffect(view) {
        view.rootView.excludeCapture()
        onDispose { /* Keep this window private for the rest of its lifetime. */ }
    }
    CompositionLocalProvider(LocalSaveableStateRegistry provides null, content = content)
}
