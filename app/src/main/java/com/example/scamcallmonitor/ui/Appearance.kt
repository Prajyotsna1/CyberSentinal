package com.example.scamcallmonitor.ui

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.edit

private enum class Appearance { DEVICE, LIGHT, DARK }
private const val THEME_KEY = "appearance"
internal fun Context.displayPrefs() = getSharedPreferences("sentinel_display", Context.MODE_PRIVATE)

@Composable
private fun appearance(): Appearance {
    val prefs = LocalContext.current.displayPrefs()
    fun read() = Appearance.entries.find { it.name == prefs.getString(THEME_KEY, null) } ?: Appearance.DARK
    var choice by remember(prefs) { mutableStateOf(read()) }
    DisposableEffect(prefs) {
        val listener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key == THEME_KEY) choice = read()
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return choice
}

@Composable
internal fun useDarkPalette() = when (appearance()) {
    Appearance.DEVICE -> isSystemInDarkTheme()
    Appearance.LIGHT -> false
    Appearance.DARK -> true
}

@Composable
internal fun AppearancePicker() {
    val s = LocalStrings.current
    val prefs = LocalContext.current.displayPrefs()
    Column(Modifier.fillMaxWidth().glassPanel().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionTitle(s.localized("Appearance", "थीम", "थीम", "Theme"), Icons.Outlined.Contrast)
        GlassSegments(listOf(
            s.localized("Device", "डिवाइस", "डिव्हाइस", "Device"),
            s.localized("Light", "लाइट", "लाइट", "Light"),
            s.localized("Dark", "डार्क", "डार्क", "Dark")
        ), appearance().ordinal, role = androidx.compose.ui.semantics.Role.RadioButton) { index ->
            prefs.edit { putString(THEME_KEY, Appearance.entries[index].name) }
        }
    }
}
