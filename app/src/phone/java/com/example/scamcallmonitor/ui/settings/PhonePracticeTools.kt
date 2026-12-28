package com.example.scamcallmonitor.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.example.scamcallmonitor.phone.PhoneScreen
import com.example.scamcallmonitor.phone.PhoneStrings
import com.example.scamcallmonitor.ui.LocalStrings

@Composable
internal fun PhonePracticeTools() {
    val strings = LocalStrings.current
    val s = remember(strings) { PhoneStrings(strings) }
    val context = LocalContext.current
    PreviewPanel(s.title, s.note) {
        PhoneScreen(s) { intent ->
            try { context.startActivity(intent); true } catch (_: RuntimeException) { false }
        }
    }
}
