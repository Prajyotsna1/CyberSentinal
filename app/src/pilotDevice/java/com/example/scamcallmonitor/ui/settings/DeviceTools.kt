package com.example.scamcallmonitor.ui.settings

import android.content.Intent
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.example.scamcallmonitor.pilot.PeerActivity
import com.example.scamcallmonitor.ui.LocalStrings

@Composable
internal fun DeviceTools() {
    val context = LocalContext.current
    Button(onClick = { context.startActivity(Intent(context, PeerActivity::class.java)) }) {
        Text(LocalStrings.current.copyFor("Join private test call", "निजी परीक्षण कॉल से जुड़ें",
            "खास चाचणी कॉलमध्ये सामील व्हा", "Private test call join karein"))
    }
}
