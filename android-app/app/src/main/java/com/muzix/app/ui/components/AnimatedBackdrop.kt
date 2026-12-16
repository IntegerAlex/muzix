package com.muzix.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

private val OrbOneFrom = Color(0xFF8B5CF6) // purple
private val OrbOneTo = Color(0xFF3B82F6) // blue
private val OrbTwoFrom = Color(0xFFEC4899) // pink
private val OrbTwoTo = Color(0xFF06B6D4) // cyan

/**
 * Two slow gradient orbs behind content. Colors interpolate over 12s and
 * reverse; with reduced motion they freeze at the end color state (per
 * `design.md`) rather than disappearing.
 */
@Composable
fun AnimatedBackdrop(modifier: Modifier = Modifier) {
    val reduced = rememberReducedMotion()
    val progress: State<Float>? = if (reduced) {
        null
    } else {
        val transition = rememberInfiniteTransition(label = "backdrop")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 12_000, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "orbColor",
        )
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val fraction = progress?.value ?: 1f
        val max = size.minDimension

        val firstCenter = Offset(size.width * 0.2f, size.height * 0.2f)
        val firstRadius = max * 0.6f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    lerp(OrbOneFrom, OrbOneTo, fraction).copy(alpha = 0.35f),
                    Color.Transparent,
                ),
                center = firstCenter,
                radius = firstRadius,
            ),
            radius = firstRadius,
            center = firstCenter,
        )

        val secondCenter = Offset(size.width * 0.85f, size.height * 0.75f)
        val secondRadius = max * 0.65f
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    lerp(OrbTwoFrom, OrbTwoTo, fraction).copy(alpha = 0.28f),
                    Color.Transparent,
                ),
                center = secondCenter,
                radius = secondRadius,
            ),
            radius = secondRadius,
            center = secondCenter,
        )
    }
}
