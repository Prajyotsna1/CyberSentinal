/*
 * CyberSentinel: Material 3 theme built from the Saffron tokens, so stock components
 * (Button, Switch, FilterChip, TextField, progress indicators) match custom ones.
 */

package com.example.scamcallmonitor.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue

private val SaffronColorScheme = darkColorScheme(
    primary = CsColors.Accent,
    onPrimary = CsColors.OnAccent,
    primaryContainer = CsColors.AccentContainer,
    onPrimaryContainer = CsColors.TextPrimary,
    secondary = CsColors.TextSecondary,
    onSecondary = CsColors.Bg,
    background = CsColors.Bg,
    onBackground = CsColors.TextPrimary,
    surface = CsColors.Surface,
    onSurface = CsColors.TextPrimary,
    surfaceVariant = CsColors.SurfaceRaised,
    onSurfaceVariant = CsColors.TextSecondary,
    surfaceContainer = CsColors.Surface,
    surfaceContainerHigh = CsColors.SurfaceRaised,
    outline = CsColors.Outline,
    outlineVariant = CsColors.Divider,
    error = CsColors.Danger,
    onError = CsColors.Bg,
    errorContainer = CsColors.DangerContainer,
    onErrorContainer = CsColors.TextPrimary,
)

/** App root: Saffron colours + the UI strings for the selected language. */
@Composable
fun SaffronTheme(content: @Composable () -> Unit) {
    val language by AppLanguageState.language.collectAsState()
    MaterialTheme(colorScheme = SaffronColorScheme) {
        CompositionLocalProvider(LocalStrings provides AppStrings.forLanguage(language), content = content)
    }
}
