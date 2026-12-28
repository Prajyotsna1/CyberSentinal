package com.example.scamcallmonitor.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeContrastTest {
    @Test fun readableTextAndWarningsInBothModes() {
        for (dark in listOf(false, true)) with(SentinelColors(dark)) {
            fun verify(ink: Color, surface: Color) {
                val a = ink.luminance() + .05f
                val b = surface.luminance() + .05f
                val contrast = maxOf(a, b) / minOf(a, b)
                assertTrue("dark=$dark $ink on $surface has contrast $contrast", contrast >= 4.5f)
            }
            for (surface in listOf(Bg, Surface, SurfaceRaised)) {
                for (ink in listOf(TextPrimary, TextSecondary, TextMuted, Accent, Safe, Warn, Danger)) {
                    verify(ink, surface)
                }
            }
            verify(Accent, AccentContainer)
            verify(OnAccentContainer, AccentContainer)
            verify(OnAccent, Accent)
            for (stop in ButtonGradient) verify(ButtonInk, stop)
            verify(material.onSecondary, material.secondary)
            verify(Safe, SafeContainer)
            verify(Danger, DangerContainer)
            verify(OnDanger, DangerStrong)
            verify(Warn, WarnContainer)
        }
    }
}
