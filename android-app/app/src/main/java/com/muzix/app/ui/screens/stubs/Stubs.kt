package com.muzix.app.ui.screens.stubs

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import com.muzix.app.ui.theme.MuzixColors
import com.muzix.app.ui.theme.MuzixTheme
import com.muzix.app.ui.theme.MuzixType
import com.muzix.app.ui.theme.Radius
import com.muzix.app.ui.theme.Spacing

/**
 * Phase 0 placeholders: each real screen from the plan replaces one of these
 * without touching the navigation graph.
 */
@Composable
private fun StubScreen(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MuzixColors.Bg)
            .padding(Spacing.xxl),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = title,
            style = MuzixType.Display,
            color = MuzixColors.TextPrimary,
        )
        Text(
            text = subtitle,
            style = MuzixType.Metadata,
            color = MuzixColors.TextMuted,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = Spacing.sm),
        )
        Text(
            text = "Phase 0 stub",
            style = MuzixType.CardHeader,
            color = MuzixColors.Accent,
            modifier = Modifier
                .padding(top = Spacing.xxl)
                .background(
                    color = MuzixColors.SurfaceIcon,
                    shape = RoundedCornerShape(Radius.iconButton),
                )
                .padding(horizontal = Spacing.md, vertical = Spacing.xs),
        )
    }
}

@Composable
fun HomeStub(modifier: Modifier = Modifier) = StubScreen(
    title = "Home",
    subtitle = "Continue listening, For you, New for you, Because you liked, Top picks, Recently played.",
    modifier = modifier,
)

@Composable
fun SearchStub(modifier: Modifier = Modifier) = StubScreen(
    title = "Search",
    subtitle = "Local + YouTube results, suggestions, filters and recent searches.",
    modifier = modifier,
)

@Composable
fun LibraryStub(modifier: Modifier = Modifier) = StubScreen(
    title = "Library",
    subtitle = "Playlists, liked songs, downloads and history.",
    modifier = modifier,
)

@Composable
fun ProfileStub(modifier: Modifier = Modifier) = StubScreen(
    title = "Profile",
    subtitle = "Name-only profile, stats, top songs and cache size.",
    modifier = modifier,
)

@Composable
fun NowPlayingStub(modifier: Modifier = Modifier) = StubScreen(
    title = "Now Playing",
    subtitle = "Player sheet, queue and lyrics.",
    modifier = modifier,
)

@Composable
fun PlaylistStub(id: String, modifier: Modifier = Modifier) = StubScreen(
    title = "Playlist",
    subtitle = "id = $id",
    modifier = modifier,
)

@Composable
fun AlbumStub(id: String, modifier: Modifier = Modifier) = StubScreen(
    title = "Album",
    subtitle = "YouTube playlist or upload collection, id = $id",
    modifier = modifier,
)

@Composable
fun ArtistStub(id: String, modifier: Modifier = Modifier) = StubScreen(
    title = "Artist",
    subtitle = "YouTube channel, id = $id",
    modifier = modifier,
)

@Composable
fun BrowseStub(modifier: Modifier = Modifier) = StubScreen(
    title = "Browse",
    subtitle = "Genre cards seed YouTube searches.",
    modifier = modifier,
)

@Composable
fun NotFoundStub(modifier: Modifier = Modifier) = StubScreen(
    title = "Not found",
    subtitle = "That link does not point anywhere in Muzix.",
    modifier = modifier,
)

@Preview(showBackground = true, backgroundColor = 0xFF0A0A0A)
@Composable
private fun HomeStubPreview() {
    MuzixTheme {
        HomeStub()
    }
}
