package com.muzix.app.ui.screens.search

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muzix.app.data.youtube.SearchKind
import com.muzix.app.data.youtube.YoutubeItem
import com.muzix.app.ui.components.EmptyState
import com.muzix.app.ui.components.SectionHeader
import com.muzix.app.ui.components.SongRow
import com.muzix.app.ui.components.SongSkeleton
import com.muzix.app.ui.components.ToastHost
import com.muzix.app.ui.theme.MuzixColors
import com.muzix.app.ui.theme.MuzixType
import com.muzix.app.ui.theme.Radius
import com.muzix.app.ui.theme.Spacing

/**
 * Search: one field over the local catalog and YouTube, filtered to tracks,
 * playlists or channels, with recent searches when the field is empty.
 */
@Composable
fun SearchScreen(
    initialQuery: String,
    onOpenAlbum: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onBrowse: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: SearchViewModel = hiltViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val recent by viewModel.recent.collectAsStateWithLifecycle()

    LaunchedEffect(initialQuery) {
        if (initialQuery.isNotBlank()) viewModel.setQuery(initialQuery)
    }

    Box(modifier.fillMaxSize().background(MuzixColors.Bg)) {
        Column(Modifier.fillMaxSize()) {
            Text(
                text = "Search",
                style = MuzixType.ScreenTitle,
                color = MuzixColors.TextPrimary,
                modifier = Modifier.padding(
                    start = Spacing.xl,
                    end = Spacing.xl,
                    top = Spacing.lg,
                    bottom = Spacing.xs,
                ),
            )

            SearchField(
                query = state.query,
                onQueryChange = viewModel::setQuery,
                onSubmit = viewModel::submit,
            )

            FilterRow(selected = state.filter, onSelect = viewModel::setFilter)

            Box(Modifier.weight(1f)) {
                when {
                    state.query.isBlank() -> RecentSearches(
                        queries = recent.map { it.query },
                        onSelect = { viewModel.setQuery(it) },
                        onRemove = { query ->
                            recent.firstOrNull { it.query == query }?.let(viewModel::removeRecent)
                        },
                        onClear = viewModel::clearRecent,
                        onBrowse = onBrowse,
                    )

                    state.loading && state.results.isEmpty() -> SearchLoading()

                    state.error != null && state.results.isEmpty() -> CenteredState {
                        EmptyState(
                            title = "Search failed",
                            message = state.error.orEmpty(),
                            actionLabel = "Try again",
                            onAction = viewModel::retry,
                        )
                    }

                    state.results.isEmpty() && !state.loading -> CenteredState {
                        EmptyState(
                            title = "No results",
                            message = "Nothing matched \"${state.query}\". Try another spelling or filter.",
                            actionLabel = "Clear search",
                            onAction = { viewModel.setQuery("") },
                        )
                    }

                    else -> ResultsList(
                        kind = state.filter,
                        results = state.results,
                        onTrackClick = { item ->
                            when (state.filter) {
                                SearchKind.TRACKS -> viewModel.play(item)
                                SearchKind.PLAYLISTS -> onOpenAlbum(item.videoId)
                                SearchKind.CHANNELS -> onOpenArtist(item.videoId.ifBlank { item.channelId })
                            }
                        },
                        onLike = { viewModel.toggleLike(it.videoId) },
                        onQueue = viewModel::queue,
                        onDownload = viewModel::download,
                    )
                }
            }
        }

        ToastHost(
            controller = viewModel.toasts,
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}

/** Filled, borderless field: [MuzixColors.InputBg] on a 12dp radius, per the design spec. */
@Composable
private fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
) {
    TextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.xl, vertical = Spacing.sm),
        placeholder = {
            Text(
                text = "Songs, artists, playlists",
                style = MuzixType.Metadata,
                color = MuzixColors.TextMuted,
            )
        },
        leadingIcon = {
            Icon(
                imageVector = Icons.Filled.Search,
                contentDescription = null,
                tint = MuzixColors.TextSecondary,
            )
        },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(
                        imageVector = Icons.Filled.Clear,
                        contentDescription = "Clear search",
                        tint = MuzixColors.TextSecondary,
                    )
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(Radius.md),
        textStyle = MuzixType.SongTitle,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MuzixColors.InputBg,
            unfocusedContainerColor = MuzixColors.InputBg,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            cursorColor = MuzixColors.Accent,
            focusedTextColor = MuzixColors.TextPrimary,
            unfocusedTextColor = MuzixColors.TextPrimary,
            focusedPlaceholderColor = MuzixColors.TextMuted,
            unfocusedPlaceholderColor = MuzixColors.TextMuted,
        ),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
    )
}

/** Pill chips: accent + dark label when selected, a quiet surface otherwise. */
@Composable
private fun FilterRow(
    selected: SearchKind,
    onSelect: (SearchKind) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.xl, vertical = Spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        SearchKind.entries.forEach { kind ->
            FilterChip(
                selected = selected == kind,
                onClick = { onSelect(kind) },
                label = { Text(kind.label(), style = MuzixType.Metadata) },
                shape = CircleShape,
                border = BorderStroke(0.dp, Color.Transparent),
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = MuzixColors.InputBg,
                    labelColor = MuzixColors.TextSecondary,
                    selectedContainerColor = MuzixColors.Accent,
                    selectedLabelColor = MuzixColors.Bg,
                ),
            )
        }
    }
}

@Composable
private fun CenteredState(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        content()
    }
}

@Composable
private fun SearchLoading() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = Spacing.xl, vertical = Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        repeat(6) { SongSkeleton() }
    }
}

@Composable
private fun ResultsList(
    kind: SearchKind,
    results: List<YoutubeItem>,
    onTrackClick: (YoutubeItem) -> Unit,
    onLike: (YoutubeItem) -> Unit,
    onQueue: (YoutubeItem) -> Unit,
    onDownload: (YoutubeItem) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = Spacing.xl,
            end = Spacing.xl,
            bottom = Spacing.xxxl,
        ),
    ) {
        item(key = "results-header") {
            SectionHeader(title = "Top results")
        }
        items(results, key = { it.videoId }) { item ->
            val downloadAction: (() -> Unit)? = if (kind == SearchKind.TRACKS) {
                { onDownload(item) }
            } else {
                null
            }
            SongRow(
                song = item,
                onClick = { onTrackClick(item) },
                onLike = { onLike(item) },
                onQueue = { onQueue(item) },
                onDownload = downloadAction,
            )
        }
    }
}

@Composable
private fun RecentSearches(
    queries: List<String>,
    onSelect: (String) -> Unit,
    onRemove: (String) -> Unit,
    onClear: () -> Unit,
    onBrowse: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = Spacing.xl, vertical = Spacing.xs),
    ) {
        item(key = "recent-header") {
            SectionHeader(
                title = "Recent searches",
                actionLabel = if (queries.isNotEmpty()) "Clear" else null,
                onAction = if (queries.isNotEmpty()) onClear else null,
            )
        }
        if (queries.isEmpty()) {
            item(key = "recent-hint") {
                Text(
                    text = "Your searches show up here. Nothing leaves this device.",
                    style = MuzixType.Metadata,
                    color = MuzixColors.TextMuted,
                    modifier = Modifier.padding(vertical = Spacing.sm),
                )
            }
        } else {
            items(queries, key = { it }) { query ->
                RecentRow(
                    query = query,
                    onClick = { onSelect(query) },
                    onRemove = { onRemove(query) },
                )
            }
        }
        item(key = "browse") {
            TextButton(
                onClick = onBrowse,
                contentPadding = PaddingValues(horizontal = Spacing.xs),
                modifier = Modifier.padding(top = Spacing.sm),
            ) {
                Text(
                    text = "Browse genres",
                    style = MuzixType.SongTitle,
                    color = MuzixColors.Accent,
                )
            }
        }
    }
}

@Composable
private fun RecentRow(
    query: String,
    onClick: () -> Unit,
    onRemove: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.md))
            .clickable(
                role = Role.Button,
                onClickLabel = "Search $query",
                onClick = onClick,
            )
            .padding(vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Filled.Search,
            contentDescription = null,
            tint = MuzixColors.TextMuted,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(Spacing.md))
        Text(
            text = query,
            style = MuzixType.SongTitle,
            color = MuzixColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onRemove) {
            Icon(
                imageVector = Icons.Filled.Delete,
                contentDescription = "Remove $query",
                tint = MuzixColors.TextMuted,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

private fun SearchKind.label(): String = when (this) {
    SearchKind.TRACKS -> "Tracks"
    SearchKind.PLAYLISTS -> "Playlists"
    SearchKind.CHANNELS -> "Channels"
}
