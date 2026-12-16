package com.muzix.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * System font only (Roboto on Android), per `design.md`. The named patterns below
 * are the ones the design system actually uses; Material defaults fill the rest.
 */
object MuzixType {
    /** Card headers: 11sp semibold, uppercase, letterSpacing 0.5, muted. */
    val CardHeader = TextStyle(
        fontFamily = FontFamily.Default,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.5.sp,
    )

    /** Song/album titles: 16sp medium, one line. */
    val SongTitle = TextStyle(
        fontFamily = FontFamily.Default,
        fontSize = 16.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = (-0.1).sp,
    )

    /** Artist name and metadata: 13sp, secondary. */
    val Metadata = TextStyle(
        fontFamily = FontFamily.Default,
        fontSize = 13.sp,
        fontWeight = FontWeight.Normal,
    )

    /** Big tab title, the Apple Music-style editorial header: 32sp bold, tight. */
    val ScreenTitle = TextStyle(
        fontFamily = FontFamily.Default,
        fontSize = 32.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.8).sp,
        lineHeight = 38.sp,
    )

    /** Shelf heading under a tab title: 20sp bold. */
    val SectionTitle = TextStyle(
        fontFamily = FontFamily.Default,
        fontSize = 20.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.3).sp,
    )

    /** Large display (28sp bold, tight tracking). */
    val Display = TextStyle(
        fontFamily = FontFamily.Default,
        fontSize = 28.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.6).sp,
    )
}

val MuzixTypography = Typography(
    displayLarge = MuzixType.Display,
    headlineMedium = MuzixType.SectionTitle,
    titleLarge = MuzixType.SectionTitle,
    titleMedium = MuzixType.SongTitle,
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontSize = 15.sp,
        fontWeight = FontWeight.Normal,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontSize = 13.sp,
        fontWeight = FontWeight.Normal,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
    ),
    labelMedium = MuzixType.Metadata,
    labelSmall = MuzixType.CardHeader,
)
