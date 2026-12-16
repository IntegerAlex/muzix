package com.muzix.app.ui.screens.nowplaying

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.muzix.app.playback.PlayerState
import com.muzix.app.playback.RepeatMode
import com.muzix.app.ui.components.Artwork
import com.muzix.app.ui.components.ArtworkBackdrop
import com.muzix.app.ui.components.PlayerIcons
import com.muzix.app.ui.components.formatDuration
import com.muzix.app.ui.screens.lyrics.LyricsPanel
import com.muzix.app.ui.theme.MuzixColors
import com.muzix.app.ui.theme.MuzixType
import com.muzix.app.ui.theme.Radius
import com.muzix.app.ui.theme.Spacing

/**
 * Full player sheet: artwork, title/channel, seek slider, transport controls,
 * volume, like and queue actions, and synchronized lyrics underneath. Loading
 * and error states come straight from [PlayerState].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingSheet(
    state: PlayerState,
    visible: Boolean,
    lyrics: String?,
    onDismiss: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleLike: () -> Unit,
    onOpenQueue: () -> Unit,
    onVolume: (Float) -> Unit,
) {
    if (!visible) return
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MuzixColors.Bg,
        contentColor = MuzixColors.TextPrimary,
        scrimColor = Color.Black.copy(alpha = 0.6f),
    ) {
        val current = state.current
        val duration = state.durationMs.takeIf { it > 0 } ?: current?.durationMs ?: 0L
        val fraction = if (duration > 0) {
            (state.positionMs.toFloat() / duration).coerceIn(0f, 1f)
        } else {
            0f
        }
        var dragFraction by remember { mutableStateOf<Float?>(null) }
        var volume by remember(visible) { mutableFloatStateOf(state.volume) }
        val liked = current?.videoId?.let { it in state.likedIds } == true
        val shownFraction = dragFraction ?: fraction
        val shownPosition = if (dragFraction != null) {
            (shownFraction * duration).toLong()
        } else {
            state.positionMs
        }

        Box(Modifier.fillMaxWidth()) {
            ArtworkBackdrop(
                url = current?.thumbnailUrl,
                modifier = Modifier.matchParentSize(),
                scrim = 0.9f,
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.xl)
                    .padding(bottom = Spacing.xxl),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
            if (current == null) {
                Text(
                    text = "Nothing playing",
                    style = MuzixType.Metadata,
                    color = MuzixColors.TextMuted,
                )
            } else {
                Artwork(
                    url = current.thumbnailUrl,
                    modifier = Modifier
                        .fillMaxWidth(0.78f)
                        .aspectRatio(1f)
                        .shadow(
                            elevation = 24.dp,
                            shape = RoundedCornerShape(Radius.xxl),
                            ambientColor = Color.Black,
                            spotColor = Color.Black,
                        ),
                    corner = Radius.xxl,
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = current.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = MuzixColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = current.channel,
                        style = MuzixType.Metadata,
                        color = MuzixColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (state.isLoading) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp),
                    color = MuzixColors.Accent,
                    trackColor = MuzixColors.SurfaceIcon,
                )
            }

            Slider(
                value = shownFraction,
                onValueChange = { dragFraction = it },
                onValueChangeFinished = {
                    val target = ((dragFraction ?: fraction) * duration).toLong()
                    dragFraction = null
                    onSeek(target)
                },
                enabled = duration > 0,
                modifier = Modifier.fillMaxWidth(),
                colors = playerSliderColors(),
            )
            Row(Modifier.fillMaxWidth()) {
                Text(
                    text = if (shownPosition <= 0) "0:00" else formatDuration(shownPosition),
                    style = MuzixType.Metadata,
                    color = MuzixColors.TextMuted,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = if (duration > 0) formatDuration(duration) else "--:--",
                    style = MuzixType.Metadata,
                    color = MuzixColors.TextMuted,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ControlIcon(
                    icon = PlayerIcons.Shuffle,
                    label = "Shuffle",
                    active = state.shuffle,
                    onClick = onToggleShuffle,
                )
                ControlIcon(
                    icon = PlayerIcons.SkipPrevious,
                    label = "Previous",
                    onClick = onPrevious,
                )
                PlayPauseButton(
                    isPlaying = state.isPlaying,
                    isLoading = state.isLoading,
                    onClick = onPlayPause,
                )
                ControlIcon(
                    icon = PlayerIcons.SkipNext,
                    label = "Next",
                    onClick = onNext,
                )
                ControlIcon(
                    icon = if (state.repeat == RepeatMode.ONE) PlayerIcons.RepeatOne else PlayerIcons.Repeat,
                    label = "Repeat ${state.repeat.name.lowercase()}",
                    active = state.repeat != RepeatMode.OFF,
                    onClick = onCycleRepeat,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = PlayerIcons.VolumeUp,
                    contentDescription = null,
                    tint = MuzixColors.TextMuted,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(Spacing.sm))
                Slider(
                    value = volume,
                    onValueChange = {
                        volume = it
                        onVolume(it)
                    },
                    modifier = Modifier.weight(1f),
                    colors = playerSliderColors(),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                IconButton(onClick = onToggleLike) {
                    Icon(
                        imageVector = if (liked) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = if (liked) "Unlike" else "Like",
                        tint = if (liked) MuzixColors.Accent else MuzixColors.TextSecondary,
                        modifier = Modifier.size(24.dp),
                    )
                }
                IconButton(onClick = onOpenQueue) {
                    Icon(
                        imageVector = PlayerIcons.QueueMusic,
                        contentDescription = "Open queue",
                        tint = MuzixColors.TextSecondary,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }

            state.error?.let { error ->
                Text(
                    text = error,
                    style = MuzixType.Metadata,
                    color = MuzixColors.Danger,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            LyricsPanel(
                lyrics = lyrics,
                positionMs = state.positionMs,
                onSeek = onSeek,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp),
            )
            }
        }
    }
}

@Composable
private fun ControlIcon(
    icon: ImageVector,
    label: String,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, modifier = Modifier.size(48.dp)) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (active) MuzixColors.Accent else MuzixColors.TextPrimary,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun PlayPauseButton(
    isPlaying: Boolean,
    isLoading: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(64.dp)
            .shadow(18.dp, CircleShape, spotColor = MuzixColors.Accent)
            .clip(CircleShape)
            .background(MuzixColors.Accent)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(28.dp),
                color = Color.Black,
                strokeWidth = 2.dp,
            )
        } else {
            Icon(
                imageVector = if (isPlaying) PlayerIcons.Pause else Icons.Filled.PlayArrow,
                contentDescription = if (isPlaying) "Pause" else "Play",
                tint = Color.Black,
                modifier = Modifier.size(32.dp),
            )
        }
    }
}

@Composable
private fun playerSliderColors() = SliderDefaults.colors(
    thumbColor = MuzixColors.Accent,
    activeTrackColor = MuzixColors.Accent,
    inactiveTrackColor = MuzixColors.SurfaceIcon,
)
