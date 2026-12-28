package com.example.scamcallmonitor.ui.settings

import android.content.Intent
import com.example.scamcallmonitor.ui.GlowButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.example.scamcallmonitor.pilot.PeerActivity
import com.example.scamcallmonitor.pilot.SpeakerActivity
import com.example.scamcallmonitor.ui.LocalStrings

@Composable
internal fun PilotDeviceTools() {
    val context = LocalContext.current
    GlowButton(LocalStrings.current.copyFor("Wi-Fi call", "वाई-फ़ाई कॉल",
        "वाय-फाय कॉल", "Wi-Fi call"),
        onClick = { context.startActivity(Intent(context, PeerActivity::class.java)) })
    GlowButton(LocalStrings.current.copyFor("Speakerphone check", "स्पीकरफ़ोन जाँच",
        "स्पीकरफोन तपासणी", "Speakerphone check"),
        onClick = { context.startActivity(Intent(context, SpeakerActivity::class.java)) })
}
