package com.muzix.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.muzix.app.data.youtube.YoutubeItem
import com.muzix.app.ui.theme.MuzixColors
import com.muzix.app.ui.theme.MuzixType
import com.muzix.app.ui.theme.Radius
import com.muzix.app.ui.theme.Spacing
import java.util.Locale

/**
 * One song line: artwork (with the playing equalizer overlaid), title/channel,
 * duration, and optional like / queue / download actions.
 */
@Composable
fun SongRow(
    song: YoutubeItem,
    playing: Boolean = false,
    cached: Boolean = false,
    onClick: () -> Unit,
    onLike: (() -> Unit)? = null,
    onQueue: (() -> Unit)? = null,
    onDownload: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.md))
            .clickable(
                role = Role.Button,
                onClickLabel = "Play ${song.title}",
                onClick = onClick,
            )
            .padding(horizontal = Spacing.xs, vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(56.dp)) {
            Artwork(
                url = song.thumbnailUrl,
                modifier = Modifier.fillMaxSize(),
                corner = Radius.sm,
            )
            if (playing) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clip(RoundedCornerShape(Radius.sm))
                        .background(Color.Black.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Equalizer(playing = true, modifier = Modifier.size(width = 20.dp, height = 16.dp))
                }
            }
        }
        Spacer(Modifier.width(Spacing.md))
        Column(Modifier.weight(1f)) {
            Text(
                text = song.title,
                style = MuzixType.SongTitle,
                color = if (playing) MuzixColors.Accent else MuzixColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = song.channel,
                    style = MuzixType.Metadata,
                    color = MuzixColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (cached) {
                    Spacer(Modifier.width(Spacing.xs))
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = "Available offline",
                        tint = MuzixColors.Accent,
                        modifier = Modifier.size(12.dp),
                    )
                }
            }
        }
        Spacer(Modifier.width(Spacing.sm))
        Text(
            text = formatDuration(song.durationMs),
            style = MuzixType.Metadata,
            color = MuzixColors.TextMuted,
        )
        onLike?.let { ActionIcon(Icons.Filled.FavoriteBorder, "Like", it) }
        onQueue?.let { ActionIcon(Icons.AutoMirrored.Filled.List, "Add to queue", it) }
        onDownload?.let { ActionIcon(MuzixIcons.Download, "Download", it) }
    }
}

@Composable
private fun ActionIcon(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, modifier = Modifier.size(48.dp)) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = MuzixColors.TextMuted,
            modifier = Modifier.size(18.dp),
        )
    }
}

private val StaticBars = floatArrayOf(0.35f, 0.6f, 0.45f, 0.55f)

/**
 * Four accent bars. Animates while [playing] (and motion is allowed); otherwise
 * holds a static profile. Drawn on a Canvas so animation only invalidates draw.
 */
@Composable
fun Equalizer(playing: Boolean, modifier: Modifier = Modifier) {
    val reduced = rememberReducedMotion()
    val heights: List<State<Float>>? = if (playing && !reduced) {
        val transition = rememberInfiniteTransition(label = "equalizer")
        val bars = ArrayList<State<Float>>(StaticBars.size)
        for (index in StaticBars.indices) {
            bars += transition.animateFloat(
                initialValue = StaticBars[index] * 0.3f,
                targetValue = StaticBars[index],
                animationSpec = infiniteRepeatable(
                    animation = tween(
                        durationMillis = 300 + index * 110,
                        easing = LinearEasing,
                    ),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "bar$index",
            )
        }
        bars
    } else {
        null
    }

    Canvas(modifier = modifier.width(24.dp).height(16.dp)) {
        val gap = 2.dp.toPx()
        val barWidth = (size.width - gap * (StaticBars.size - 1)) / StaticBars.size
        for (index in StaticBars.indices) {
            val fraction = heights?.get(index)?.value ?: StaticBars[index]
            val barHeight = size.height * fraction
            drawRoundRect(
                color = MuzixColors.Accent,
                topLeft = Offset(index * (barWidth + gap), size.height - barHeight),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(1.dp.toPx()),
            )
        }
    }
}

/** `3:45` / `1:02:03`; `--:--` when the duration is unknown (live streams, errors). */
internal fun formatDuration(durationMs: Long): String {
    if (durationMs <= 0) return "--:--"
    val totalSeconds = durationMs / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.ROOT, "%d:%02d", minutes, seconds)
    }
}
