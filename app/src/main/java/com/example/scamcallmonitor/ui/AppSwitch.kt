/*
 * CyberSentinel: the one switch style for the app.
 *
 * Material's defaults drew the OFF thumb in the theme's dark outline colour on a dark track,
 * which was nearly invisible. Every state is set explicitly here so on, off and disabled all read.
 */

package com.example.scamcallmonitor.ui

import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

@Composable
fun AppSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedThumbColor = CsColors.OnAccent,
            checkedTrackColor = CsColors.Accent,
            checkedBorderColor = CsColors.Accent,
            uncheckedThumbColor = CsColors.TextSecondary,
            uncheckedTrackColor = CsColors.SurfaceRaised,
            uncheckedBorderColor = CsColors.TextMuted,
            disabledCheckedThumbColor = CsColors.Bg,
            disabledCheckedTrackColor = CsColors.Accent.copy(alpha = 0.35f),
            disabledCheckedBorderColor = CsColors.Accent.copy(alpha = 0.35f),
            disabledUncheckedThumbColor = CsColors.TextMuted.copy(alpha = 0.55f),
            disabledUncheckedTrackColor = CsColors.Surface,
            disabledUncheckedBorderColor = CsColors.Outline
        )
    )
}
