package com.muzix.app.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color

/**
 * Design tokens ported from `design.md`. Dark-only: there is no light palette.
 */
object MuzixColors {
    // Base
    val Bg = Color(0xFF0A0A0A)
    val Surface = Color(0xFF121212)
    val SurfaceElevated = Color(0xFF1A1A1A)
    val SurfaceIcon = Color(0xFF242424)
    val CardBg = Color(0xD9121212) // rgba(18,18,18,0.85)

    // Text
    val TextPrimary = Color(0xFFFFFFFF)
    val TextSecondary = Color(0x8CFFFFFF) // rgba(255,255,255,0.55)
    val TextMuted = Color(0x73FFFFFF) // rgba(255,255,255,0.45)

    // Accent and feedback
    val Accent = Color(0xFF1DB954)
    val Danger = Color(0xFFF43F5E)
    val Border = Color(0x26FFFFFF) // rgba(255,255,255,0.15)

    // Glass
    val GlassBlueTint = Color(0x1A1E50C8) // rgba(30,80,200,0.10)
    val GlassAndroidDarkBase = Color(0x40000000) // rgba(0,0,0,0.25)

    // Input
    val InputBg = Color(0x0DFFFFFF) // rgba(255,255,255,0.05)
    val InputBorder = Color(0x2EFFFFFF) // rgba(255,255,255,0.18)
    val InputBorderFocus = Color(0x801DB954) // rgba(29,185,84,0.5)
}

val MuzixDarkColorScheme = darkColorScheme(
    primary = MuzixColors.Accent,
    onPrimary = Color.Black,
    primaryContainer = MuzixColors.Accent,
    onPrimaryContainer = Color.Black,
    secondary = MuzixColors.TextSecondary,
    onSecondary = MuzixColors.TextPrimary,
    secondaryContainer = MuzixColors.SurfaceIcon,
    onSecondaryContainer = MuzixColors.TextPrimary,
    tertiary = MuzixColors.Accent,
    background = MuzixColors.Bg,
    onBackground = MuzixColors.TextPrimary,
    surface = MuzixColors.Surface,
    onSurface = MuzixColors.TextPrimary,
    surfaceVariant = MuzixColors.SurfaceElevated,
    onSurfaceVariant = MuzixColors.TextSecondary,
    surfaceContainer = MuzixColors.Surface,
    surfaceContainerHigh = MuzixColors.SurfaceElevated,
    surfaceContainerHighest = MuzixColors.SurfaceIcon,
    outline = MuzixColors.Border,
    outlineVariant = MuzixColors.Border,
    error = MuzixColors.Danger,
    onError = MuzixColors.TextPrimary,
)
