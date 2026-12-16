package com.muzix.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable

private val MuzixShapes = Shapes(
    extraSmall = RoundedCornerShape(Radius.sm),
    small = RoundedCornerShape(Radius.sm),
    medium = RoundedCornerShape(Radius.md),
    large = RoundedCornerShape(Radius.xl),
    extraLarge = RoundedCornerShape(Radius.xxl),
)

/**
 * Dark-only theme. There is intentionally no `darkTheme` parameter: the app has
 * one look, per `design.md`.
 */
@Composable
fun MuzixTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MuzixDarkColorScheme,
        typography = MuzixTypography,
        shapes = MuzixShapes,
        content = content,
    )
}
