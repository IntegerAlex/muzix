package com.muzix.app.ui.screens.home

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.muzix.app.data.repository.HomeSection
import com.muzix.app.ui.components.Artwork
import com.muzix.app.ui.components.ArtworkBackdrop
import com.muzix.app.ui.components.EmptyState
import com.muzix.app.ui.components.SectionHeader
import com.muzix.app.ui.components.SongSkeleton
import com.muzix.app.ui.components.TrackCard
import com.muzix.app.ui.theme.MuzixColors
import com.muzix.app.ui.theme.MuzixType
import com.muzix.app.ui.theme.Radius
import com.muzix.app.ui.theme.Spacing
import java.time.LocalTime

/**
 * Home: a greeting and the six history-driven carousels from [HomeViewModel].
 * Pull to refresh re-queries YouTube and recomputes the ranking.
 */
@Composable
fun HomeScreen(
    onBrowse: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: HomeViewModel = hiltViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val playingId by viewModel.playingId.collectAsStateWithLifecycle()
    val greeting = remember { greetingFor(LocalTime.now().hour) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MuzixColors.Bg),
    ) {
        Column(Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.md)) {
            Text(
                text = greeting,
                style = MuzixType.Display,
                color = MuzixColors.TextPrimary,
            )
            Text(
                text = "What do you want to hear?",
                style = MuzixType.Metadata,
                color = MuzixColors.TextMuted,
            )
        }

        PullToRefreshBox(
            isRefreshing = state.refreshing,
            onRefresh = viewModel::refresh,
            modifier = Modifier.weight(1f),
        ) {
            when {
                state.loading -> HomeLoading()

                state.error != null && state.sections.isEmpty() -> EmptyState(
                    title = "Home is out of tune",
                    message = state.error.orEmpty(),
                    actionLabel = "Try again",
                    onAction = viewModel::refresh,
                )

                state.sections.isEmpty() -> EmptyState(
                    title = "Nothing here yet",
                    message = "Play a few tracks and Home fills up with your own taste. Or start from a genre.",
                    actionLabel = "Browse genres",
                    onAction = onBrowse,
                )

                else -> HomeSections(
                    sections = state.sections,
                    playingId = playingId,
                    onPlay = viewModel::play,
                )
            }
        }
    }
}

@Composable
private fun HomeSections(
    sections: List<HomeSection>,
    playingId: String?,
    onPlay: (com.muzix.app.data.youtube.YoutubeItem, HomeSection) -> Unit,
) {
    val heroSection = sections.firstOrNull()
    val hero = heroSection?.items?.firstOrNull()
    LazyColumn(
        contentPadding = PaddingValues(bottom = Spacing.xxxl),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        if (hero != null && heroSection != null) {
            item(key = "hero") {
                HomeHero(song = hero, label = heroSection.title) { onPlay(hero, heroSection) }
            }
        }
        items(sections, key = { it.title }) { section ->
            Column(Modifier.fillMaxWidth()) {
                SectionHeader(title = section.title)
                section.reason?.let { reason ->
                    Text(
                        text = reason,
                        style = MuzixType.Metadata,
                        color = MuzixColors.TextMuted,
                        modifier = Modifier.padding(horizontal = Spacing.lg),
                    )
                }
                LazyRow(
                    contentPadding = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.xs),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    items(section.items, key = { it.videoId }) { item ->
                        TrackCard(
                            song = item,
                            playing = item.videoId == playingId,
                            onClick = { onPlay(item, section) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeHero(song: com.muzix.app.data.youtube.YoutubeItem, label: String, onPlay: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.lg)
            .height(200.dp)
            .clip(RoundedCornerShape(Radius.xxl)),
    ) {
        ArtworkBackdrop(url = song.thumbnailUrl, modifier = Modifier.matchParentSize())
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(Spacing.lg),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
        ) {
            Artwork(
                url = song.thumbnailUrl,
                modifier = Modifier
                    .size(104.dp)
                    .shadow(
                        elevation = 18.dp,
                        shape = RoundedCornerShape(Radius.lg),
                        ambientColor = Color.Black,
                        spotColor = Color.Black,
                    )
                    .clip(RoundedCornerShape(Radius.lg)),
                corner = Radius.lg,
            )
            Column(Modifier.weight(1f)) {
                Text(
                    text = label.uppercase(),
                    style = MuzixType.CardHeader,
                    color = MuzixColors.Accent,
                )
                Text(
                    text = song.title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MuzixColors.TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = song.channel,
                    style = MuzixType.Metadata,
                    color = MuzixColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(Spacing.sm))
                FilledIconButton(
                    onClick = onPlay,
                    modifier = Modifier
                        .size(48.dp)
                        .shadow(12.dp, CircleShape, spotColor = MuzixColors.Accent),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MuzixColors.Accent,
                        contentColor = MuzixColors.Bg,
                    ),
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = "Play ${song.title}")
                }
            }
        }
    }
}

@Composable
private fun HomeLoading() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        repeat(2) {
            Text(
                text = " ",
                style = MuzixType.CardHeader,
                modifier = Modifier.padding(top = Spacing.md),
            )
            repeat(3) { SongSkeleton() }
        }
    }
}
