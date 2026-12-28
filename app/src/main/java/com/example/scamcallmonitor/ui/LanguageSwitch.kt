package com.example.scamcallmonitor.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.example.scamcallmonitor.alerts.AlertLanguage

private val languages = listOf(AlertLanguage.HINDI, AlertLanguage.ENGLISH, AlertLanguage.MARATHI, AlertLanguage.HINGLISH)

/** Full names in System. On Home the same choices expand from a compact language button. */
@Composable
fun LanguageSwitch(modifier: Modifier = Modifier, compact: Boolean = false, iconOnly: Boolean = false) {
    val context = LocalContext.current
    val current = LocalStrings.current.language
    val label = LocalStrings.current.languageLabel
    var expanded by remember { mutableStateOf(false) }
    val choose: (AlertLanguage) -> Unit = {
        expanded = false
        AppLanguageState.set(context, it)
    }
    if (!compact) {
        Box(modifier) {
            GlassSegments(languages.map { it.displayName }, languages.indexOf(current), role = Role.RadioButton) {
                choose(languages[it])
            }
        }
        return
    }
    Box(modifier) {
        val angle by animateFloatAsState(if (expanded) 180f else 0f, label = "Language menu")
        Row(Modifier.glassPanel(radius = 24.dp)
            .clickable(role = Role.Button) { expanded = !expanded }
            .semantics { contentDescription = "$label · ${current.displayName}" }
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)) {
            Icon(Icons.Outlined.Translate, null, Modifier.size(if (iconOnly) 22.dp else 18.dp), CsColors.TextSecondary)
            if (!iconOnly) {
                Text(current.shortLabel, style = MaterialTheme.typography.labelLarge)
                Icon(Icons.Outlined.ExpandMore, null, Modifier.size(16.dp).rotate(angle), CsColors.TextMuted)
            }
        }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }, modifier = Modifier.widthIn(min = 192.dp),
            shape = RoundedCornerShape(24.dp), containerColor = CsColors.Surface) {
            languages.forEach { language ->
                val selected = current == language
                DropdownMenuItem(onClick = { choose(language) },
                    modifier = Modifier.semantics { this.selected = selected },
                    text = { Text(language.displayName, color = if (selected) CsColors.Accent else CsColors.TextPrimary) },
                    trailingIcon = { if (selected) Icon(Icons.Outlined.Check, null, tint = CsColors.Accent) })
            }
        }
    }
}
