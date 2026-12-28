package com.example.scamcallmonitor.ui

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.example.scamcallmonitor.R

/** Shared by all tracks. Only warnings use the caution and danger roles. */
@Immutable
internal class SentinelColors(val dark: Boolean) {
    private fun tone(day: Long, night: Long) = Color(if (dark) night else day)

    val Bg = tone(0xFFFFFAF1, 0xFF100F0D)
    val Surface = tone(0xFFFFFFFF, 0xFF1E1D1A)
    val SurfaceRaised = tone(0xFFF5ECDE, 0xFF2B2925)
    val Outline = tone(0xFF80735E, 0xFFB0A28D)
    val Divider = tone(0xFFE8DDCA, 0xFF413C34)
    val TextPrimary = tone(0xFF211A0F, 0xFFFFFBF4)
    val TextSecondary = tone(0xFF524736, 0xFFE0D8C9)
    val TextMuted = tone(0xFF655B4F, 0xFFBFB6A7)

    val Accent = tone(0xFF804C00, 0xFFFFD252)
    val OnAccent = tone(0xFFFFFFFF, 0xFF261900)
    val AccentContainer = tone(0xFFFFE7A4, 0xFF473410)
    val OnAccentContainer = tone(0xFF492700, 0xFFFFF1C4)
    val ButtonInk = Color(0xFF291B05)
    val ButtonGradient = listOf(Color(0xFFFFE483), Color(0xFFFFCE3D), Color(0xFFFFAD21))
    val Safe = tone(0xFF00624B, 0xFF81E4B9)
    val SafeContainer = tone(0xFFD7F6E7, 0xFF0C392D)
    val Warn = tone(0xFF8B3609, 0xFFFFA77D)
    val WarnContainer = tone(0xFFFFEBDE, 0xFF48251C)
    val Danger = tone(0xFFA51D41, 0xFFFF9DAE)
    val DangerContainer = tone(0xFFFFE1E8, 0xFF461B2B)
    val DangerStrong = Color(0xFFB5183D)
    val OnDanger = Color.White

    val CatFakePolice = Danger
    val CatCourier = Warn
    val CatBankKyc = Accent
    val CatLoanLottery = tone(0xFF5746A5, 0xFFC4BEFF)
    val CatJobTask = Safe
    val CatInvestment = tone(0xFF90255A, 0xFFFFA6D0)
    val CatOtpDuringCall = tone(0xFF005D76, 0xFF6FDEFC)
    val CatOther = TextSecondary

    val material = (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = Accent, onPrimary = OnAccent, primaryContainer = AccentContainer,
        onPrimaryContainer = OnAccentContainer, surfaceTint = Accent,
        secondary = tone(0xFF745535, 0xFFF4D4A7), onSecondary = OnAccent,
        secondaryContainer = AccentContainer, onSecondaryContainer = OnAccentContainer,
        tertiary = Safe, onTertiary = tone(0xFFFFFFFF, 0xFF003829),
        tertiaryContainer = SafeContainer, onTertiaryContainer = Safe,
        background = Bg, onBackground = TextPrimary, surface = Bg, onSurface = TextPrimary,
        surfaceVariant = SurfaceRaised, onSurfaceVariant = TextSecondary,
        surfaceDim = tone(0xFFE9DED1, 0xFF100F0D), surfaceBright = tone(0xFFFFFFFF, 0xFF3D3933),
        surfaceContainerLowest = tone(0xFFFFFFFF, 0xFF0C0B09),
        surfaceContainerLow = tone(0xFFFBF3E8, 0xFF181714),
        surfaceContainer = SurfaceRaised, surfaceContainerHigh = tone(0xFFF4ECDE, 0xFF302D28),
        surfaceContainerHighest = tone(0xFFEBE0CE, 0xFF393630),
        inverseSurface = TextPrimary, inverseOnSurface = Bg, inversePrimary = tone(0xFFFFD252, 0xFF804C00),
        outline = Outline, outlineVariant = Divider, error = Danger,
        onError = tone(0xFFFFFFFF, 0xFF630F0C), errorContainer = DangerContainer, onErrorContainer = Danger
    )
}

private val day = SentinelColors(false)
private val night = SentinelColors(true)
private val LocalPalette = staticCompositionLocalOf { night }
internal val CsColors: SentinelColors
    @Composable @ReadOnlyComposable get() = LocalPalette.current

private val jakarta = FontFamily(
    *listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold).map { weight ->
        Font(R.font.plus_jakarta_sans, weight,
            variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))
    }.toTypedArray()
)

private fun face(size: Int, height: Int, weight: FontWeight = FontWeight.Normal, tracking: Double = 0.0) =
    TextStyle(fontFamily = jakarta, fontSize = size.sp, lineHeight = height.sp,
        fontWeight = weight, letterSpacing = tracking.sp)

private val type = Typography(
    displayLarge = face(54, 62, FontWeight.Medium, -1.8),
    displayMedium = face(44, 53, FontWeight.Medium, -1.4),
    displaySmall = face(36, 44, FontWeight.SemiBold, -1.15),
    headlineLarge = face(32, 40, FontWeight.SemiBold, -1.0),
    headlineMedium = face(27, 35, FontWeight.SemiBold, -0.8),
    headlineSmall = face(24, 31, FontWeight.SemiBold, -0.6),
    titleLarge = face(21, 28, FontWeight.SemiBold, -0.48),
    titleMedium = face(16, 23, FontWeight.SemiBold),
    titleSmall = face(14, 20, FontWeight.SemiBold),
    bodyLarge = face(16, 24),
    bodyMedium = face(14, 21),
    bodySmall = face(13, 19),
    labelLarge = face(14, 20, FontWeight.SemiBold),
    labelMedium = face(12, 17, FontWeight.SemiBold),
    labelSmall = face(11, 16, FontWeight.Medium)
)

@Composable
fun SaffronTheme(darkTheme: Boolean = useDarkPalette(), content: @Composable () -> Unit) {
    val language by AppLanguageState.language.collectAsState()
    val palette = if (darkTheme) night else day
    val view = LocalView.current
    if (!view.isInEditMode) {
        val window = androidx.activity.compose.LocalActivity.current?.window
        if (window != null) SideEffect {
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }
    MaterialExpressiveTheme(colorScheme = palette.material, typography = type) {
        CompositionLocalProvider(
            LocalPalette provides palette,
            LocalContentColor provides palette.TextPrimary,
            LocalStrings provides AppStrings.forLanguage(language),
            content = content
        )
    }
}
