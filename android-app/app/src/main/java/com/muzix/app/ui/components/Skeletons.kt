package com.muzix.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
import com.muzix.app.ui.theme.MuzixColors
import com.muzix.app.ui.theme.Radius
import com.muzix.app.ui.theme.Spacing

/**
 * Shimmering placeholder fill. Reads the animated phase inside `drawBehind`, so
 * the animation only invalidates drawing, never layout or composition. Honors
 * reduced motion by holding a static gradient.
 */
@Composable
private fun Modifier.shimmer(shape: RoundedCornerShape): Modifier {
    val reduced = rememberReducedMotion()
    val phase: State<Float>? = if (reduced) {
        null
    } else {
        val transition = rememberInfiniteTransition(label = "shimmer")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1300, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "shimmerPhase",
        )
    }
    return drawBehind {
        val progress = phase?.value ?: 0.5f
        val sweep = size.width * 0.6f + 1f
        val start = -sweep + progress * (size.width + 2 * sweep)
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(
                    MuzixColors.SurfaceElevated,
                    MuzixColors.SurfaceIcon,
                    MuzixColors.SurfaceElevated,
                ),
                start = Offset(start, 0f),
                end = Offset(start + sweep, size.height),
            ),
            cornerRadius = CornerRadius(shape.topStart.toPx(size, this)),
        )
    }
}

/** Placeholder matching one [SongRow]. */
@Composable
fun SongSkeleton(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.xs, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(48.dp).shimmer(RoundedCornerShape(Radius.sm)))
        Spacer(Modifier.width(Spacing.md))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Box(Modifier.fillMaxWidth(0.7f).height(14.dp).shimmer(RoundedCornerShape(4.dp)))
            Box(Modifier.fillMaxWidth(0.4f).height(10.dp).shimmer(RoundedCornerShape(4.dp)))
        }
        Spacer(Modifier.width(Spacing.md))
        Box(Modifier.size(12.dp).shimmer(RoundedCornerShape(6.dp)))
    }
}

/** Placeholder for a grid card: square artwork plus two text lines. */
@Composable
fun CardSkeleton(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .shimmer(RoundedCornerShape(Radius.xl)),
        )
        Box(Modifier.fillMaxWidth(0.8f).height(12.dp).shimmer(RoundedCornerShape(4.dp)))
        Box(Modifier.fillMaxWidth(0.5f).height(10.dp).shimmer(RoundedCornerShape(4.dp)))
    }
}
