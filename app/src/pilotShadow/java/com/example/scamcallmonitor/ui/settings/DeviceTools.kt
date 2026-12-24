package com.example.scamcallmonitor.ui.settings

import androidx.compose.runtime.*
import com.example.scamcallmonitor.pilot.shadow.ShadowScreen
import com.example.scamcallmonitor.pilot.shadow.ShadowStrings
import com.example.scamcallmonitor.ui.LocalStrings

@Composable
internal fun DeviceTools() {
    val strings = LocalStrings.current
    val copy = remember(strings) { ShadowStrings(strings) }
    PreviewPanel(copy.title, copy.off) {
        var iteration by remember { mutableIntStateOf(0) }
        key(iteration) { ShadowScreen(copy) { iteration++ } }
    }
}
