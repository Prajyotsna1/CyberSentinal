package com.example.scamcallmonitor.phone

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** No URI from an intent, clipboard, detected message or incoming number can reach this path. */
internal fun dialIntent(digits: String): Intent {
    require(dialable(digits))
    return Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", digits, null))
}

@Composable
internal fun Pad(inCall: Boolean, press: (Char) -> Unit) {
    for (row in (if (inCall) "123456789*0#" else "123456789+0 ").chunked(3)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            for (digit in row) {
                if (digit == ' ') Spacer(Modifier.weight(1f))
                else FilledTonalButton(onClick = { press(digit) }, modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                    contentPadding = PaddingValues(4.dp)) { Text(digit.toString(), fontSize = 22.sp) }
            }
        }
    }
}
