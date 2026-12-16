package com.muzix.app.ui.screens.artist

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
 * Artist detail: a YouTube channel, presented like an Apple Music artist page.
 *
 * The channel has no curator structure in [ArtistViewModel] (it returns a flat
 * track list), so the page is the hero plus a "Popular" list; there are no real
 * playlists to grid without inventing data.
 */
@Composable
fun ArtistScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: ArtistViewModel = hiltViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val playingId by viewModel.playingId.collectAsStateWithLifecycle()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MuzixColors.Bg),
    ) {
        when {
            state.loading -> ArtistLoading(onBack)

            state.error != null && state.tracks.isEmpty() -> {
                DetailTopBar(onBack)
                EmptyState(
                    title = "Artist unavailable",
                    message = state.error.orEmpty(),
                    actionLabel = "Try again",
                    onAction = viewModel::load,
                )
            }

            state.tracks.isEmpty() -> {
                DetailTopBar(onBack)
                EmptyState(
                    title = "Nothing from this artist",
                    message = "No tracks from this channel are cached yet.",
                )
            }

            else -> LazyColumn(
                contentPadding = PaddingValues(bottom = Spacing.xxxl),
            ) {
                item(key = "hero") {
                    ArtistHero(
                        name = state.name,
                        artworkUrl = state.tracks.first().thumbnailUrl,
                        songCount = state.tracks.size,
                        onBack = onBack,
                        onPlay = { viewModel.play(0) },
                        onShuffle = viewModel::shuffle,
                        onReload = viewModel::load,
                    )
                }
                item(key = "popular-header") {
                    Box(Modifier.padding(horizontal = Spacing.lg)) {
                        SectionHeader(title = "Popular")
                    }
                }
                itemsIndexed(state.tracks, key = { _, item -> item.videoId }) { index, item ->
                    SongRow(
                        song = item,
                        playing = item.videoId == playingId,
                        onClick = { viewModel.play(index) },
                        modifier = Modifier.padding(horizontal = Spacing.md),
                    )
                }
            }
        }
    }
}

@Composable
private fun ArtistHero(
    name: String,
    artworkUrl: String?,
    songCount: Int,
    onBack: () -> Unit,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    onReload: () -> Unit,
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
                text = "ARTIST",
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
                PlayPill(onClick = onPlay)
                ShufflePill(onClick = onShuffle)
                Spacer(Modifier.weight(1f))
                Box {
                    HeroIconButton(Icons.Filled.MoreVert, "More") { menuOpen = true }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("Refresh") },
                            leadingIcon = { Icon(Icons.Filled.Refresh, contentDescription = null) },
                            onClick = {
                                menuOpen = false
                                onReload()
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
private fun ArtistLoading(onBack: () -> Unit) {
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

private fun songCountLabel(count: Int): String =
    "$count ${if (count == 1) "song" else "songs"}"
