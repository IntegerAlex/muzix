package com.muzix.app.ui.screens.library

import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muzix.app.data.db.PlaylistEntity
import com.muzix.app.data.youtube.YoutubeItem
import com.muzix.app.ui.components.Artwork
import com.muzix.app.ui.components.CardSkeleton
import com.muzix.app.ui.components.EmptyState
import com.muzix.app.ui.components.SongRow
import com.muzix.app.ui.components.SongSkeleton
import com.muzix.app.ui.theme.MuzixColors
import com.muzix.app.ui.theme.MuzixType
import com.muzix.app.ui.theme.Radius
import com.muzix.app.ui.theme.Spacing

private val Tabs = listOf("Playlists", "Liked", "Downloads", "History")

private val ContentPadding = PaddingValues(
    start = Spacing.xl,
    end = Spacing.xl,
    bottom = Spacing.xxxl,
)

/**
 * Library: local playlists, liked songs, downloaded audio and history behind a
 * segmented pill row, with artwork-forward content under an editorial title.
 */
@Composable
fun LibraryScreen(
    onOpenPlaylist: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: LibraryViewModel = hiltViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showCreateDialog by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MuzixColors.Bg),
    ) {
        Text(
            text = "Library",
            style = MuzixType.ScreenTitle,
            color = MuzixColors.TextPrimary,
            modifier = Modifier.padding(
                start = Spacing.xl,
                end = Spacing.xl,
                top = Spacing.lg,
                bottom = Spacing.md,
            ),
        )

        SegmentedPills(options = Tabs, selected = tab, onSelect = { tab = it })
        Spacer(Modifier.height(Spacing.lg))

        when {
            state.loading -> LibrarySkeleton(tab = tab, modifier = Modifier.weight(1f))

            state.error != null -> Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                EmptyState(
                    title = "Library unavailable",
                    message = state.error.orEmpty(),
                    actionLabel = "Try again",
                    onAction = viewModel::retry,
                )
            }

            tab == 0 -> PlaylistsTab(
                playlists = state.playlists,
                onOpen = onOpenPlaylist,
                onCreate = { showCreateDialog = true },
                modifier = Modifier.weight(1f),
            )

            tab == 1 -> SongsTab(
                items = state.liked,
                emptyTitle = "No liked songs",
                emptyMessage = "Tap the heart on any song and it lands here.",
                onPlay = viewModel::play,
                onLike = viewModel::toggleLike,
                onRefresh = viewModel::retry,
                modifier = Modifier.weight(1f),
            )

            tab == 2 -> DownloadsTab(
                downloads = state.downloads,
                onPlay = { entry -> entry.item?.let { viewModel.play(it, listOf(it)) } },
                onRemove = viewModel::removeDownload,
                onTogglePin = viewModel::setPinned,
                onRefresh = viewModel::retry,
                modifier = Modifier.weight(1f),
            )

            else -> SongsTab(
                items = state.history,
                emptyTitle = "No history yet",
                emptyMessage = "Tracks you play show up here, newest first.",
                onPlay = viewModel::play,
                onLike = viewModel::toggleLike,
                onRefresh = viewModel::retry,
                modifier = Modifier.weight(1f),
            )
        }
    }

    if (showCreateDialog) {
        CreatePlaylistDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { name ->
                viewModel.createPlaylist(name)
                showCreateDialog = false
            },
        )
    }
}

/** Pill row: the selected pill is the accent container with dark text. */
@Composable
private fun SegmentedPills(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = Spacing.xl),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        options.forEachIndexed { index, label ->
            val active = index == selected
            Text(
                text = label,
                style = MuzixType.Metadata.copy(
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                ),
                color = if (active) MuzixColors.Bg else MuzixColors.TextSecondary,
                maxLines = 1,
                modifier = Modifier
                    .clip(RoundedCornerShape(percent = 50))
                    .background(if (active) MuzixColors.Accent else MuzixColors.InputBg)
                    .selectable(selected = active, role = Role.Tab) { onSelect(index) }
                    .padding(horizontal = Spacing.md, vertical = Spacing.md),
            )
        }
    }
}

@Composable
private fun PlaylistsTab(
    playlists: List<PlaylistEntity>,
    onOpen: (Long) -> Unit,
    onCreate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = modifier,
        contentPadding = ContentPadding,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.lg),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (playlists.isEmpty()) "Your playlists" else "${playlists.size} playlists",
                    style = MuzixType.Metadata,
                    color = MuzixColors.TextMuted,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onCreate) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(Spacing.xs))
                    Text("New playlist", color = MuzixColors.Accent)
                }
            }
        }
        if (playlists.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                EmptyState(
                    title = "No playlists yet",
                    message = "Start one, then add songs from a playlist's Add button.",
                    actionLabel = "New playlist",
                    onAction = onCreate,
                )
            }
        } else {
            items(count = playlists.size, key = { playlists[it].id }) { index ->
                PlaylistCard(
                    playlist = playlists[index],
                    onClick = { onOpen(playlists[index].id) },
                )
            }
        }
    }
}

@Composable
private fun PlaylistCard(playlist: PlaylistEntity, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(Radius.lg))
            .clickable(onClick = onClick)
            .padding(bottom = Spacing.xs),
    ) {
        Artwork(
            url = null,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .shadow(
                    elevation = 10.dp,
                    shape = RoundedCornerShape(Radius.lg),
                    ambientColor = Color.Black,
                    spotColor = Color.Black,
                )
                .clip(RoundedCornerShape(Radius.lg)),
            corner = Radius.lg,
        )
        Spacer(Modifier.height(Spacing.sm))
        Text(
            text = playlist.name,
            style = MuzixType.SongTitle,
            color = MuzixColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = "Updated " + DateUtils.getRelativeTimeSpanString(playlist.updatedAt),
            style = MuzixType.Metadata,
            color = MuzixColors.TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SongsTab(
    items: List<YoutubeItem>,
    emptyTitle: String,
    emptyMessage: String,
    onPlay: (YoutubeItem, List<YoutubeItem>) -> Unit,
    onLike: (String) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) {
        Box(modifier, contentAlignment = Alignment.Center) {
            EmptyState(
                title = emptyTitle,
                message = emptyMessage,
                actionLabel = "Refresh",
                onAction = onRefresh,
            )
        }
        return
    }
    LazyColumn(modifier = modifier, contentPadding = ContentPadding) {
        item {
            Text(
                text = "${items.size} ${if (items.size == 1) "song" else "songs"}",
                style = MuzixType.Metadata,
                color = MuzixColors.TextMuted,
                modifier = Modifier.padding(bottom = Spacing.sm),
            )
        }
        items(items, key = { it.videoId }) { item ->
            SongRow(
                song = item,
                onClick = { onPlay(item, items) },
                onLike = { onLike(item.videoId) },
            )
        }
    }
}

@Composable
private fun DownloadsTab(
    downloads: List<DownloadEntry>,
    onPlay: (DownloadEntry) -> Unit,
    onRemove: (DownloadEntry) -> Unit,
    onTogglePin: (String, Boolean) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    if (downloads.isEmpty()) {
        Box(modifier, contentAlignment = Alignment.Center) {
            EmptyState(
                title = "No downloads",
                message = "Tracks you keep offline live here and play without a connection.",
                actionLabel = "Refresh",
                onAction = onRefresh,
            )
        }
        return
    }
    LazyColumn(modifier = modifier, contentPadding = ContentPadding) {
        item {
            Text(
                text = "${downloads.size} saved · " +
                    Formatter.formatFileSize(context, downloads.sumOf { it.bytes }),
                style = MuzixType.Metadata,
                color = MuzixColors.TextMuted,
                modifier = Modifier.padding(bottom = Spacing.sm),
            )
        }
        items(downloads, key = { it.videoId }) { entry ->
            DownloadRow(
                entry = entry,
                onPlay = { onPlay(entry) },
                onRemove = { onRemove(entry) },
                onTogglePin = { onTogglePin(entry.videoId, !entry.pinned) },
            )
        }
    }
}

@Composable
private fun DownloadRow(
    entry: DownloadEntry,
    onPlay: () -> Unit,
    onRemove: () -> Unit,
    onTogglePin: () -> Unit,
) {
    val context = LocalContext.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.md))
            .clickable(
                role = Role.Button,
                onClickLabel = "Play ${entry.item?.title ?: entry.videoId}",
                onClick = onPlay,
            )
            .padding(horizontal = Spacing.xs, vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(
            url = entry.item?.thumbnailUrl,
            modifier = Modifier.size(56.dp),
            corner = Radius.sm,
        )
        Spacer(Modifier.width(Spacing.md))
        Column(Modifier.weight(1f)) {
            Text(
                text = entry.item?.title ?: entry.videoId,
                style = MuzixType.SongTitle,
                color = MuzixColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = Formatter.formatFileSize(context, entry.bytes) +
                    if (entry.pinned) " · Saved offline" else "",
                style = MuzixType.Metadata,
                color = MuzixColors.TextMuted,
                maxLines = 1,
            )
        }
        IconButton(onClick = onTogglePin) {
            Icon(
                imageVector = Icons.Filled.Star,
                contentDescription = if (entry.pinned) "Unpin" else "Keep offline",
                tint = if (entry.pinned) MuzixColors.Accent else MuzixColors.TextMuted,
                modifier = Modifier.size(18.dp),
            )
        }
        IconButton(onClick = onRemove) {
            Icon(
                imageVector = Icons.Filled.Delete,
                contentDescription = "Remove download",
                tint = MuzixColors.TextMuted,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun LibrarySkeleton(tab: Int, modifier: Modifier = Modifier) {
    if (tab == 0) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = modifier,
            contentPadding = ContentPadding,
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.lg),
        ) {
            items(count = 4) { CardSkeleton() }
        }
    } else {
        Column(modifier = modifier.padding(horizontal = Spacing.xl)) {
            repeat(6) { SongSkeleton() }
        }
    }
}

@Composable
private fun CreatePlaylistDialog(
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New playlist") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                placeholder = { Text("Playlist name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onCreate(name) },
                enabled = name.isNotBlank(),
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
