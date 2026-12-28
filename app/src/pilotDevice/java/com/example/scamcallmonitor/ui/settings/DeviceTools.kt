package com.example.scamcallmonitor.ui.settings

import android.content.Intent
import com.example.scamcallmonitor.ui.GlowButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.example.scamcallmonitor.pilot.PeerActivity
import com.example.scamcallmonitor.ui.LocalStrings

@Composable
internal fun DeviceTools() {
    val context = LocalContext.current
    GlowButton(LocalStrings.current.copyFor("Join private test call", "निजी परीक्षण कॉल से जुड़ें",
        "खास चाचणी कॉलमध्ये सामील व्हा", "Private test call join karein"),
        onClick = { context.startActivity(Intent(context, PeerActivity::class.java)) })
}
