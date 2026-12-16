package com.muzix.app.ui.screens.playlist

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muzix.app.data.youtube.YoutubeItem
import com.muzix.app.ui.components.Artwork
import com.muzix.app.ui.components.ArtworkBackdrop
import com.muzix.app.ui.components.CardSkeleton
import com.muzix.app.ui.components.EmptyState
import com.muzix.app.ui.components.SectionHeader
import com.muzix.app.ui.components.SongRow
import com.muzix.app.ui.components.SongSkeleton
import com.muzix.app.ui.theme.MuzixColors
import com.muzix.app.ui.theme.MuzixType
import com.muzix.app.ui.theme.Radius
import com.muzix.app.ui.theme.Spacing

/**
 * Playlist detail: play, rename, reorder, remove, delete and add songs.
 *
 * Editorial hero (artwork over its own backdrop, big title, Play/Shuffle pills,
 * overflow menu) with the editable tracklist underneath.
 */
@Composable
fun PlaylistScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: PlaylistViewModel = hiltViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val playingId by viewModel.playingId.collectAsStateWithLifecycle()

    var renaming by remember { mutableStateOf(false) }
    var confirmingDelete by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MuzixColors.Bg),
    ) {
        when {
            state.loading -> PlaylistLoading(onBack)

            state.error != null -> {
                DetailTopBar(onBack)
                EmptyState(
                    title = "Playlist unavailable",
                    message = state.error.orEmpty(),
                )
            }

            else -> LazyColumn(
                contentPadding = PaddingValues(bottom = Spacing.xxxl),
            ) {
                item(key = "hero") {
                    PlaylistHero(
                        name = state.playlist?.name ?: "Playlist",
                        artworkUrl = state.tracks.firstOrNull()?.item?.thumbnailUrl,
                        songCount = state.tracks.size,
                        onBack = onBack,
                        onPlay = { viewModel.play(0) },
                        onShuffle = viewModel::shuffle,
                        onRename = { renaming = true },
                        onAddSongs = viewModel::openAddSongs,
                        onDelete = { confirmingDelete = true },
                    )
                }
                if (state.tracks.isEmpty()) {
                    item(key = "empty") {
                        EmptyState(
                            title = "No songs yet",
                            message = "Add songs from YouTube search and they appear here.",
                            actionLabel = "Add songs",
                            onAction = viewModel::openAddSongs,
                        )
                    }
                } else {
                    item(key = "tracks-header") {
                        Box(Modifier.padding(horizontal = Spacing.lg)) {
                            SectionHeader(title = "Tracks")
                        }
                    }
                    itemsIndexed(state.tracks, key = { _, entry -> entry.entryId }) { index, entry ->
                        PlaylistTrackRow(
                            entry = entry,
                            playing = entry.item.videoId == playingId,
                            canMoveUp = index > 0,
                            canMoveDown = index < state.tracks.lastIndex,
                            onClick = { viewModel.play(index) },
                            onMove = { delta -> viewModel.move(index, delta) },
                            onRemove = { viewModel.remove(entry) },
                        )
                    }
                }
            }
        }
    }

    if (renaming) {
        InputDialog(
            title = "Rename playlist",
            initial = state.playlist?.name.orEmpty(),
            placeholder = "Playlist name",
            confirmLabel = "Rename",
            onDismiss = { renaming = false },
            onConfirm = { name ->
                viewModel.rename(name)
                renaming = false
            },
        )
    }

    if (confirmingDelete) {
        AlertDialog(
            onDismissRequest = { confirmingDelete = false },
            shape = RoundedCornerShape(Radius.xxl),
            containerColor = MuzixColors.SurfaceElevated,
            titleContentColor = MuzixColors.TextPrimary,
            textContentColor = MuzixColors.TextSecondary,
            title = { Text("Delete playlist?") },
            text = { Text("The playlist is removed. The songs stay in your catalog.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmingDelete = false
                        viewModel.delete(onDeleted = onBack)
                    },
                ) {
                    Text("Delete", color = MuzixColors.Danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmingDelete = false }) { Text("Cancel") }
            },
        )
    }

    if (state.addingSongs) {
        AddSongsDialog(
            query = state.searchQuery,
            searching = state.searching,
            results = state.searchResults,
            onQueryChange = viewModel::setSearchQuery,
            onAdd = viewModel::add,
            onDismiss = viewModel::closeAddSongs,
        )
    }
}

@Composable
private fun PlaylistHero(
    name: String,
    artworkUrl: String?,
    songCount: Int,
    onBack: () -> Unit,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    onRename: () -> Unit,
    onAddSongs: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        ArtworkBackdrop(url = artworkUrl, modifier = Modifier.matchParentSize())
        Column(Modifier.padding(horizontal = Spacing.lg)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HeroIconButton(Icons.Filled.ArrowBack, "Back", onBack)
            }
            Spacer(Modifier.height(Spacing.xxl))
            Artwork(
                url = artworkUrl,
                modifier = Modifier
                    .size(180.dp)
                    .shadow(
                        elevation = 24.dp,
                        shape = RoundedCornerShape(Radius.lg),
                        ambientColor = Color.Black,
                        spotColor = Color.Black,
                    )
                    .clip(RoundedCornerShape(Radius.lg)),
                corner = Radius.lg,
            )
            Spacer(Modifier.height(Spacing.xl))
            Text(
                text = "PLAYLIST",
                style = MuzixType.CardHeader,
                color = MuzixColors.Accent,
            )
            Spacer(Modifier.height(Spacing.xs))
            Text(
                text = name,
                style = MuzixType.ScreenTitle,
                color = MuzixColors.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(Spacing.xs))
            Text(
                text = songCountLabel(songCount),
                style = MuzixType.Metadata,
                color = MuzixColors.TextSecondary,
            )
            Spacer(Modifier.height(Spacing.lg))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                PlayPill(onClick = onPlay, enabled = songCount > 0)
                ShufflePill(onClick = onShuffle, enabled = songCount > 0)
                Spacer(Modifier.weight(1f))
                Box {
                    HeroIconButton(Icons.Filled.MoreVert, "More") { menuOpen = true }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("Rename") },
                            leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                            onClick = {
                                menuOpen = false
                                onRename()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Add songs") },
                            leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null) },
                            onClick = {
                                menuOpen = false
                                onAddSongs()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Delete", color = MuzixColors.Danger) },
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.Delete,
                                    contentDescription = null,
                                    tint = MuzixColors.Danger,
                                )
                            },
                            onClick = {
                                menuOpen = false
                                onDelete()
                            },
                        )
                    }
                }
            }
            Spacer(Modifier.height(Spacing.xl))
        }
    }
}

@Composable
private fun PlaylistTrackRow(
    entry: PlaylistTrack,
    playing: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onClick: () -> Unit,
    onMove: (Int) -> Unit,
    onRemove: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.padding(horizontal = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SongRow(
            song = entry.item,
            playing = playing,
            onClick = onClick,
            modifier = Modifier.weight(1f),
        )
        Box {
            IconButton(onClick = { menuOpen = true }) {
                Icon(
                    Icons.Filled.MoreVert,
                    contentDescription = "Song options",
                    tint = MuzixColors.TextMuted,
                )
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(
                    text = { Text("Move up") },
                    leadingIcon = { Icon(Icons.Filled.KeyboardArrowUp, contentDescription = null) },
                    enabled = canMoveUp,
                    onClick = {
                        menuOpen = false
                        onMove(-1)
                    },
                )
                DropdownMenuItem(
                    text = { Text("Move down") },
                    leadingIcon = { Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null) },
                    enabled = canMoveDown,
                    onClick = {
                        menuOpen = false
                        onMove(1)
                    },
                )
                DropdownMenuItem(
                    text = { Text("Remove", color = MuzixColors.Danger) },
                    leadingIcon = {
                        Icon(
                            Icons.Filled.Delete,
                            contentDescription = null,
                            tint = MuzixColors.Danger,
                        )
                    },
                    onClick = {
                        menuOpen = false
                        onRemove()
                    },
                )
            }
        }
    }
}

@Composable
private fun PlaylistLoading(onBack: () -> Unit) {
    DetailTopBar(onBack)
    Column(Modifier.padding(horizontal = Spacing.lg)) {
        CardSkeleton(Modifier.padding(top = Spacing.lg).width(180.dp))
        Spacer(Modifier.height(Spacing.lg))
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            SkeletonPill(width = 120.dp)
            SkeletonPill(width = 110.dp)
        }
        Spacer(Modifier.height(Spacing.xl))
        repeat(5) { SongSkeleton() }
    }
}

@Composable
private fun DetailTopBar(onBack: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.Filled.ArrowBack, contentDescription = "Back", tint = MuzixColors.TextPrimary)
        }
    }
}

@Composable
private fun HeroIconButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.28f)),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = MuzixColors.TextPrimary,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun PlayPill(onClick: () -> Unit, enabled: Boolean = true) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = MuzixColors.Accent,
            contentColor = MuzixColors.Bg,
        ),
        contentPadding = PaddingValues(horizontal = Spacing.xl, vertical = Spacing.sm),
    ) {
        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(Spacing.xs))
        Text(text = "Play", style = MuzixType.SongTitle)
    }
}

@Composable
private fun ShufflePill(onClick: () -> Unit, enabled: Boolean = true) {
    FilledTonalButton(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = MuzixColors.SurfaceIcon,
            contentColor = MuzixColors.TextPrimary,
        ),
        contentPadding = PaddingValues(horizontal = Spacing.xl, vertical = Spacing.sm),
    ) {
        Text(text = "Shuffle", style = MuzixType.SongTitle)
    }
}

@Composable
private fun SkeletonPill(width: Dp) {
    Box(
        Modifier
            .size(width = width, height = 40.dp)
            .clip(CircleShape)
            .background(MuzixColors.SurfaceElevated),
    )
}

@Composable
private fun AddSongsDialog(
    query: String,
    searching: Boolean,
    results: List<YoutubeItem>,
    onQueryChange: (String) -> Unit,
    onAdd: (YoutubeItem) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(Radius.xxl),
        containerColor = MuzixColors.SurfaceElevated,
        titleContentColor = MuzixColors.TextPrimary,
        textContentColor = MuzixColors.TextSecondary,
        title = { Text("Add songs") },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    placeholder = { Text("Search YouTube") },
                    singleLine = true,
                    shape = RoundedCornerShape(Radius.lg),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (searching) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = Spacing.xs),
                        color = MuzixColors.Accent,
                    )
                }
                if (query.isNotBlank() && !searching && results.isEmpty()) {
                    Text(
                        text = "No matches",
                        style = MuzixType.Metadata,
                        color = MuzixColors.TextMuted,
                        modifier = Modifier.padding(top = Spacing.md),
                    )
                }
                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    items(results, key = { it.videoId }) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(Radius.md))
                                .clickable { onAdd(item) }
                                .padding(vertical = Spacing.sm, horizontal = Spacing.xs),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Artwork(
                                url = item.thumbnailUrl,
                                modifier = Modifier.size(40.dp),
                                corner = Radius.sm,
                            )
                            Spacer(Modifier.width(Spacing.md))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    style = MuzixType.SongTitle,
                                    color = MuzixColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = item.channel,
                                    style = MuzixType.Metadata,
                                    color = MuzixColors.TextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Icon(
                                Icons.Filled.Add,
                                contentDescription = "Add ${item.title}",
                                tint = MuzixColors.Accent,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        },
    )
}

@Composable
private fun InputDialog(
    title: String,
    initial: String,
    placeholder: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var value by rememberSaveable(initial) { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(Radius.xxl),
        containerColor = MuzixColors.SurfaceElevated,
        titleContentColor = MuzixColors.TextPrimary,
        textContentColor = MuzixColors.TextSecondary,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                placeholder = { Text(placeholder) },
                singleLine = true,
                shape = RoundedCornerShape(Radius.lg),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(value) },
                enabled = value.isNotBlank(),
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

private fun songCountLabel(count: Int): String =
    "$count ${if (count == 1) "song" else "songs"}"
