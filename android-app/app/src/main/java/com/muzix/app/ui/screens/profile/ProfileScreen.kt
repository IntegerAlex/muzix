package com.muzix.app.ui.screens.profile

import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muzix.app.data.repository.AnalyticsTotals
import com.muzix.app.data.repository.toYoutubeItem
import com.muzix.app.data.youtube.YoutubeItem
import com.muzix.app.ui.components.EmptyState
import com.muzix.app.ui.components.SectionHeader
import com.muzix.app.ui.components.SongRow
import com.muzix.app.ui.components.SongSkeleton
import com.muzix.app.ui.components.ToastHost
import com.muzix.app.ui.components.TrackCard
import com.muzix.app.ui.theme.MuzixColors
import com.muzix.app.ui.theme.MuzixType
import com.muzix.app.ui.theme.Radius
import com.muzix.app.ui.theme.Spacing
import kotlin.math.roundToInt

private const val STORAGE_CAP_BYTES = 2L * 1024 * 1024 * 1024
private const val SHELF_LIMIT = 10

/**
 * Profile: identity, local listening numbers, and the on-device shelves -
 * recently played, top songs, liked songs, and the cache they all live in.
 */
@Composable
fun ProfileScreen(modifier: Modifier = Modifier) {
    val viewModel: ProfileViewModel = hiltViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    var editingName by rememberSaveable { mutableStateOf(false) }
    var confirmingClear by rememberSaveable { mutableStateOf(false) }

    Box(modifier.fillMaxSize().background(MuzixColors.Bg)) {
        LazyColumn(contentPadding = PaddingValues(bottom = Spacing.xxxl)) {
            item {
                Text(
                    text = "Profile",
                    style = MuzixType.ScreenTitle,
                    color = MuzixColors.TextPrimary,
                    modifier = Modifier.padding(
                        start = Spacing.xl,
                        end = Spacing.xl,
                        top = Spacing.lg,
                        bottom = Spacing.sm,
                    ),
                )
            }
            item {
                IdentityHeader(
                    name = state.name.ifBlank { "Listener" },
                    onEdit = { editingName = true },
                )
            }

            when {
                state.loading -> items(4) {
                    SongSkeleton(Modifier.padding(horizontal = Spacing.xl))
                }

                state.error != null -> item {
                    EmptyState(
                        title = "Stats unavailable",
                        message = state.error.orEmpty(),
                        actionLabel = "Try again",
                        onAction = viewModel::refresh,
                    )
                }

                else -> {
                    item { StatsGrid(totals = state.totals) }

                    item {
                        val discovery = state.discovery
                        if (discovery != null) {
                            Text(
                                text = "${discovery.newTracksInWindow} new tracks this week · " +
                                    "${discovery.distinctChannels} channels explored",
                                style = MuzixType.Metadata,
                                color = MuzixColors.TextMuted,
                                modifier = Modifier.padding(
                                    horizontal = Spacing.xl,
                                    vertical = Spacing.md,
                                ),
                            )
                        }
                    }

                    item {
                        Shelf(
                            title = "Recently played",
                            songs = state.recentlyPlayed,
                            emptyHint = "Play something and it shows up here.",
                            onPlay = viewModel::play,
                        )
                    }

                    item { PaddedSectionHeader("Top songs") }
                    if (state.topSongs.isEmpty()) {
                        item {
                            EmptyState(
                                title = "No top songs yet",
                                message = "Your most-listened tracks rank here once you play a few.",
                                actionLabel = "Refresh",
                                onAction = viewModel::refresh,
                            )
                        }
                    } else {
                        items(state.topSongs, key = { it.track.videoId }) { stat ->
                            SongRow(
                                song = stat.track.toYoutubeItem(),
                                onClick = { viewModel.playTopSong(stat) },
                                modifier = Modifier.padding(horizontal = Spacing.lg),
                            )
                        }
                    }

                    item {
                        Shelf(
                            title = "Liked",
                            songs = state.liked.take(SHELF_LIMIT),
                            emptyHint = "Songs you like are collected here.",
                            onPlay = viewModel::play,
                            count = state.liked.size,
                        )
                    }

                    item {
                        PaddedSectionHeader("On this device")
                        StorageCard(
                            cacheBytes = state.cacheBytes,
                            downloadCount = state.downloads.size,
                            likedCount = state.liked.size,
                            onClear = { confirmingClear = true },
                        )
                    }
                }
            }
        }

        ToastHost(
            controller = viewModel.toasts,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }

    if (confirmingClear) {
        AlertDialog(
            onDismissRequest = { confirmingClear = false },
            title = { Text("Clear cache?") },
            text = { Text("Cached audio will be deleted and re-downloaded when needed. Downloads you pinned are kept.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmingClear = false
                        viewModel.clearCache()
                    },
                ) {
                    Text("Clear", color = MuzixColors.Danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmingClear = false }) { Text("Cancel") }
            },
        )
    }

    if (editingName) {
        NameDialog(
            current = state.name,
            onDismiss = { editingName = false },
            onSave = { name ->
                viewModel.setName(name)
                editingName = false
            },
        )
    }
}

@Composable
private fun IdentityHeader(name: String, onEdit: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.xl, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AvatarRing(initials = initialsOf(name), modifier = Modifier.size(72.dp))
        Spacer(Modifier.width(Spacing.lg))
        Column(Modifier.weight(1f)) {
            Text(
                text = name,
                style = MuzixType.SectionTitle,
                color = MuzixColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "Your taste, kept on this device",
                style = MuzixType.Metadata,
                color = MuzixColors.TextMuted,
                maxLines = 2,
            )
        }
        IconButton(onClick = onEdit) {
            Icon(
                imageVector = Icons.Filled.Edit,
                contentDescription = "Edit name",
                tint = MuzixColors.TextSecondary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/** Circular initials badge with an accent-tinted gradient ring. */
@Composable
private fun AvatarRing(initials: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .shadow(
                elevation = 16.dp,
                shape = CircleShape,
                ambientColor = MuzixColors.Accent,
                spotColor = MuzixColors.Accent,
            )
            .background(
                brush = Brush.linearGradient(
                    listOf(
                        MuzixColors.Accent,
                        MuzixColors.Accent.copy(alpha = 0.35f),
                        MuzixColors.SurfaceIcon,
                    ),
                ),
                shape = CircleShape,
            )
            .padding(3.dp)
            .background(MuzixColors.SurfaceElevated, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initials,
            style = MuzixType.SectionTitle,
            color = MuzixColors.TextPrimary,
        )
    }
}

@Composable
private fun StatsGrid(totals: AnalyticsTotals?) {
    val completion = totals?.let {
        if (it.events == 0) "0%" else "${it.completions * 100 / it.events}%"
    } ?: "0%"
    Column(
        modifier = Modifier.padding(horizontal = Spacing.xl, vertical = Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            StatTile(
                value = totals?.events?.toString() ?: "0",
                label = "Plays",
                modifier = Modifier.weight(1f),
            )
            StatTile(
                value = totals?.tracks?.toString() ?: "0",
                label = "Tracks",
                modifier = Modifier.weight(1f),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            StatTile(
                value = ((totals?.playedMs ?: 0L) / 60_000).toString(),
                label = "Minutes",
                modifier = Modifier.weight(1f),
            )
            StatTile(
                value = completion,
                label = "Completed",
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun StatTile(value: String, label: String, modifier: Modifier = Modifier) {
    SurfaceCard(modifier = modifier) {
        Text(
            text = value,
            style = MuzixType.Display,
            color = MuzixColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = label.uppercase(),
            style = MuzixType.CardHeader,
            color = MuzixColors.TextMuted,
        )
    }
}

/** Horizontal artwork shelf with a counted heading and a quiet empty hint. */
@Composable
private fun Shelf(
    title: String,
    songs: List<YoutubeItem>,
    emptyHint: String,
    onPlay: (YoutubeItem, List<YoutubeItem>) -> Unit,
    count: Int = songs.size,
) {
    PaddedSectionHeader(if (count > 0) "$title · $count" else title)
    if (songs.isEmpty()) {
        Text(
            text = emptyHint,
            style = MuzixType.Metadata,
            color = MuzixColors.TextMuted,
            modifier = Modifier.padding(horizontal = Spacing.xl, vertical = Spacing.xs),
        )
    } else {
        LazyRow(
            contentPadding = PaddingValues(horizontal = Spacing.xl, vertical = Spacing.xs),
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            items(songs, key = { it.videoId }) { song ->
                TrackCard(
                    song = song,
                    onClick = { onPlay(song, songs) },
                    width = 140.dp,
                )
            }
        }
    }
}

@Composable
private fun StorageCard(
    cacheBytes: Long,
    downloadCount: Int,
    likedCount: Int,
    onClear: () -> Unit,
) {
    val context = LocalContext.current
    val fraction = (cacheBytes.toFloat() / STORAGE_CAP_BYTES).coerceIn(0f, 1f)
    SurfaceCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.xl),
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = Formatter.formatFileSize(context, cacheBytes),
                style = MuzixType.Display,
                color = MuzixColors.TextPrimary,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "of 2 GB",
                style = MuzixType.Metadata,
                color = MuzixColors.TextMuted,
                modifier = Modifier.padding(bottom = Spacing.xs),
            )
        }
        Spacer(Modifier.height(Spacing.md))
        StorageBar(fraction = fraction)
        Spacer(Modifier.height(Spacing.xs))
        Text(
            text = "${(fraction * 100).roundToInt()}% used",
            style = MuzixType.Metadata,
            color = MuzixColors.TextMuted,
        )
        Spacer(Modifier.height(Spacing.md))
        StorageRow(label = "Downloads", value = downloadCount.toString())
        StorageRow(label = "Liked songs", value = likedCount.toString())
        TextButton(
            onClick = onClear,
            contentPadding = PaddingValues(horizontal = 0.dp),
        ) {
            Text("Clear cache", color = MuzixColors.Danger)
        }
    }
}

@Composable
private fun StorageBar(fraction: Float) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(RoundedCornerShape(percent = 50))
            .background(MuzixColors.SurfaceIcon),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction)
                .fillMaxHeight()
                .background(
                    Brush.horizontalGradient(
                        listOf(MuzixColors.Accent, MuzixColors.Accent.copy(alpha = 0.6f)),
                    ),
                ),
        )
    }
}

@Composable
private fun StorageRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MuzixType.Metadata,
            color = MuzixColors.TextSecondary,
            modifier = Modifier.weight(1f),
        )
        Text(text = value, style = MuzixType.SongTitle, color = MuzixColors.TextPrimary)
    }
}

@Composable
private fun PaddedSectionHeader(title: String) {
    Box(Modifier.padding(horizontal = Spacing.xl)) {
        SectionHeader(title = title)
    }
}

/** Rounded editorial surface: elevated fill, hairline border, 16dp corners. */
@Composable
private fun SurfaceCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(Radius.lg))
            .background(MuzixColors.SurfaceElevated)
            .border(1.dp, MuzixColors.Border, RoundedCornerShape(Radius.lg))
            .padding(Spacing.lg),
        content = content,
    )
}

/** First letters of up to two words, e.g. "Ada Lovelace" -> "AL". */
private fun initialsOf(name: String): String {
    val words = name.trim().split(' ').filter { it.isNotBlank() }
    if (words.isEmpty()) return "M"
    return words.take(2).map { it.first().uppercaseChar() }.joinToString("")
}

@Composable
private fun NameDialog(
    current: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var name by remember(current) { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Your name") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                placeholder = { Text("Listener") },
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(name) }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
