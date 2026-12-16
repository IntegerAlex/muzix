package com.muzix.app.ui.screens.queue

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.muzix.app.data.youtube.YoutubeItem
import com.muzix.app.playback.PlayerState
import com.muzix.app.ui.components.Artwork
import com.muzix.app.ui.components.EmptyState
import com.muzix.app.ui.components.Equalizer
import com.muzix.app.ui.theme.MuzixColors
import com.muzix.app.ui.theme.MuzixType
import com.muzix.app.ui.theme.Radius
import com.muzix.app.ui.theme.Spacing
import kotlin.math.abs

private val SleepOptions = listOf(15L to "15 min", 30L to "30 min", 60L to "60 min")

/**
 * Up Next sheet: a large editorial header, the now-playing track pinned in an
 * accented card, then the remaining queue as numbered rows with up/down
 * reordering (no drag library), remove and tap-to-play. Sleep-timer pills and an
 * autoplay switch sit below the list, with a restrained clear-all action.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueuePanel(
    state: PlayerState,
    visible: Boolean,
    onDismiss: () -> Unit,
    onPlay: (Int) -> Unit,
    onRemove: (String) -> Unit,
    onReorder: (Int, Int) -> Unit,
    onClear: () -> Unit,
    onSleepTimer: (Long?) -> Unit,
    onToggleAutoplay: () -> Unit,
) {
    if (!visible) return
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val current = state.current
    // Everything except the pinned now-playing entry, keeping original queue indices.
    val upNext = state.queue.withIndex().filter { current == null || it.index != state.index }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MuzixColors.Surface,
        contentColor = MuzixColors.TextPrimary,
        scrimColor = Color.Black.copy(alpha = 0.6f),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(
                start = Spacing.xl,
                end = Spacing.xl,
                top = Spacing.sm,
                bottom = Spacing.xxxl,
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            item(key = "header") {
                QueueHeader(count = state.queue.size)
            }

            if (current != null) {
                stickyHeader(key = "now-playing") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MuzixColors.Surface)
                            .padding(vertical = Spacing.xs),
                    ) {
                        NowPlayingCard(item = current, playing = state.isPlaying)
                    }
                }
            }

            if (state.queue.isEmpty()) {
                item(key = "empty") {
                    EmptyState(
                        title = "Queue is empty",
                        message = "Songs you play or add will show up here.",
                    )
                }
            } else {
                itemsIndexed(
                    items = upNext,
                    key = { _, entry -> "${entry.value.videoId}:${entry.index}" },
                ) { position, entry ->
                    val queueIndex = entry.index
                    QueueRow(
                        number = queueIndex + 1,
                        item = entry.value,
                        playing = queueIndex == state.index && state.isPlaying,
                        canMoveUp = position > 0,
                        canMoveDown = position < upNext.lastIndex,
                        onPlay = { onPlay(queueIndex) },
                        onRemove = { onRemove(entry.value.videoId) },
                        onMoveUp = { onReorder(queueIndex, upNext[position - 1].index) },
                        onMoveDown = { onReorder(queueIndex, upNext[position + 1].index) },
                    )
                }
            }

            item(key = "sleep") {
                Spacer(Modifier.height(Spacing.sm))
                SleepTimerChips(endsAt = state.sleepTimerEndsAt, onSleepTimer = onSleepTimer)
            }

            item(key = "autoplay") {
                Spacer(Modifier.height(Spacing.xs))
                AutoplayRow(autoplay = state.autoplay, onToggleAutoplay = onToggleAutoplay)
            }

            if (state.queue.isNotEmpty()) {
                item(key = "clear") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(onClick = onClear) {
                            Text(
                                text = "Clear all",
                                style = MuzixType.Metadata,
                                color = MuzixColors.Danger,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QueueHeader(count: Int) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = Spacing.sm, bottom = Spacing.xs),
    ) {
        Text(
            text = "Up Next",
            style = MuzixType.ScreenTitle,
            color = MuzixColors.TextPrimary,
        )
        if (count > 0) {
            Text(
                text = if (count == 1) "1 song queued" else "$count songs queued",
                style = MuzixType.Metadata,
                color = MuzixColors.TextMuted,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

/** The pinned now-playing entry: accent-tinted card carrying the artwork and state. */
@Composable
private fun NowPlayingCard(item: YoutubeItem, playing: Boolean) {
    val shape = RoundedCornerShape(Radius.lg)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(
                elevation = 10.dp,
                shape = shape,
                ambientColor = Color.Black,
                spotColor = Color.Black,
            )
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(
                        MuzixColors.Accent.copy(alpha = 0.20f),
                        MuzixColors.SurfaceElevated,
                    ),
                ),
            )
            .padding(Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(url = item.thumbnailUrl, modifier = Modifier.size(56.dp), corner = Radius.md)
        Spacer(Modifier.width(Spacing.md))
        Column(Modifier.weight(1f)) {
            Text(
                text = "NOW PLAYING",
                style = MuzixType.CardHeader,
                color = MuzixColors.Accent,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = item.title,
                style = MuzixType.SongTitle,
                color = MuzixColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (playing) {
                    Equalizer(playing = true, modifier = Modifier.size(width = 16.dp, height = 12.dp))
                    Spacer(Modifier.width(Spacing.xs))
                }
                Text(
                    text = item.channel,
                    style = MuzixType.Metadata,
                    color = MuzixColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun QueueRow(
    number: Int,
    item: YoutubeItem,
    playing: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onPlay: () -> Unit,
    onRemove: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.lg))
            .clickable(role = Role.Button, onClickLabel = "Play ${item.title}", onClick = onPlay)
            .padding(start = Spacing.sm, top = Spacing.xs, bottom = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = number.toString(),
            style = MuzixType.Metadata,
            color = MuzixColors.TextMuted,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(24.dp),
        )
        Spacer(Modifier.width(Spacing.sm))
        Artwork(url = item.thumbnailUrl, modifier = Modifier.size(44.dp), corner = Radius.md)
        Spacer(Modifier.width(Spacing.md))
        Column(Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MuzixType.SongTitle,
                color = MuzixColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (playing) {
                    Equalizer(playing = true, modifier = Modifier.size(width = 16.dp, height = 12.dp))
                    Spacer(Modifier.width(Spacing.xs))
                }
                Text(
                    text = item.channel,
                    style = MuzixType.Metadata,
                    color = MuzixColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        ReorderButton(
            icon = Icons.Filled.KeyboardArrowUp,
            label = "Move up",
            enabled = canMoveUp,
            onClick = onMoveUp,
        )
        ReorderButton(
            icon = Icons.Filled.KeyboardArrowDown,
            label = "Move down",
            enabled = canMoveDown,
            onClick = onMoveDown,
        )
        IconButton(onClick = onRemove, modifier = Modifier.size(48.dp)) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = "Remove from queue",
                tint = MuzixColors.TextMuted,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/** 48dp touch target for the queue reorder arrows. */
@Composable
private fun ReorderButton(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(48.dp)) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (enabled) MuzixColors.TextMuted else MuzixColors.Border,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun SleepTimerChips(endsAt: Long?, onSleepTimer: (Long?) -> Unit) {
    var selected by remember(endsAt) { mutableStateOf(nearestSleepChip(endsAt)) }

    Column(Modifier.fillMaxWidth()) {
        Text(
            text = "Sleep timer",
            style = MuzixType.CardHeader,
            color = MuzixColors.TextMuted,
        )
        Spacer(Modifier.height(Spacing.sm))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            SleepChip(label = "Off", selected = selected == null) {
                selected = null
                onSleepTimer(null)
            }
            SleepOptions.forEach { (minutes, label) ->
                SleepChip(label = label, selected = selected == minutes) {
                    selected = minutes
                    onSleepTimer(minutes * 60_000L)
                }
            }
        }
    }
}

/** Pill-shaped timer chip: accent-tinted when selected, quiet otherwise. */
@Composable
private fun SleepChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val background by animateColorAsState(
        targetValue = if (selected) MuzixColors.Accent.copy(alpha = 0.18f) else MuzixColors.SurfaceElevated,
        label = "sleepChipBackground",
    )
    val content by animateColorAsState(
        targetValue = if (selected) MuzixColors.Accent else MuzixColors.TextSecondary,
        label = "sleepChipContent",
    )
    Text(
        text = label,
        style = MuzixType.Metadata,
        color = content,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(background)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = Spacing.lg, vertical = 10.dp),
    )
}

@Composable
private fun AutoplayRow(autoplay: Boolean, onToggleAutoplay: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.lg))
            .background(MuzixColors.SurfaceElevated)
            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Autoplay", style = MuzixType.SongTitle, color = MuzixColors.TextPrimary)
            Text(
                text = "Keep playing related songs when the queue ends",
                style = MuzixType.Metadata,
                color = MuzixColors.TextSecondary,
            )
        }
        Spacer(Modifier.width(Spacing.sm))
        Switch(
            checked = autoplay,
            onCheckedChange = { onToggleAutoplay() },
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.Black,
                checkedTrackColor = MuzixColors.Accent,
            ),
        )
    }
}

/** The chip matching the remaining sleep time, or null when no timer fits. */
private fun nearestSleepChip(endsAt: Long?): Long? {
    if (endsAt == null) return null
    val remainingMinutes = ((endsAt - System.currentTimeMillis()) / 60_000L).coerceAtLeast(0L)
    val nearest = SleepOptions.minByOrNull { abs(it.first - remainingMinutes) }?.first ?: return null
    return nearest.takeIf { abs(it - remainingMinutes) <= 1 }
}
