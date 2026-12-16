package com.muzix.app.ui.screens.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.muzix.app.ui.components.MuzixIcons
import com.muzix.app.ui.theme.MuzixColors
import com.muzix.app.ui.theme.MuzixType
import com.muzix.app.ui.theme.Radius
import com.muzix.app.ui.theme.Spacing

/** Cold-start genres: each card seeds a YouTube search, the only content source. */
private val Genres = listOf(
    "Pop", "Hip-Hop", "Rock", "Electronic", "R&B", "Indie",
    "Lo-fi", "Jazz", "Classical", "Metal", "Folk", "Latin",
    "Afrobeats", "Bollywood",
)

/**
 * Local, artwork-free palette for the genre tiles. Kept here (not in the theme)
 * because these gradients belong to Browse, not to the design system.
 */
private val GenreGradients = listOf(
    listOf(Color(0xFF2E7D5B), Color(0xFF0E2A1F)), // emerald
    listOf(Color(0xFFB04A6A), Color(0xFF2A0F1A)), // rose
    listOf(Color(0xFF4A5FC1), Color(0xFF11162E)), // indigo
    listOf(Color(0xFFC07A2C), Color(0xFF2A1808)), // amber
)

@Composable
fun BrowseScreen(
    onSearch: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MuzixColors.Bg),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = Spacing.sm, end = Spacing.sm, top = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = MuzixColors.TextPrimary,
                )
            }
        }
        Text(
            text = "Browse",
            style = MuzixType.ScreenTitle,
            color = MuzixColors.TextPrimary,
            modifier = Modifier.padding(horizontal = Spacing.xl),
        )
        Text(
            text = "Pick a genre. Muzix searches YouTube for it.",
            style = MuzixType.Metadata,
            color = MuzixColors.TextMuted,
            modifier = Modifier.padding(horizontal = Spacing.xl, vertical = Spacing.xs),
        )
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(
                start = Spacing.xl,
                end = Spacing.xl,
                top = Spacing.md,
                bottom = Spacing.xxxl,
            ),
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            itemsIndexed(Genres, key = { _, genre -> genre }) { index, genre ->
                GenreCard(
                    genre = genre,
                    gradient = GenreGradients[index % GenreGradients.size],
                    onClick = { onSearch(genre) },
                )
            }
        }
    }
}

@Composable
private fun GenreCard(
    genre: String,
    gradient: List<Color>,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(108.dp)
            .shadow(
                elevation = 10.dp,
                shape = RoundedCornerShape(Radius.lg),
                ambientColor = Color.Black,
                spotColor = Color.Black,
            )
            .clip(RoundedCornerShape(Radius.lg))
            .background(Brush.linearGradient(gradient))
            .clickable(
                role = Role.Button,
                onClickLabel = "Browse $genre",
                onClick = onClick,
            ),
    ) {
        // Bottom scrim keeps the bold label readable on the brightest gradients.
        Box(
            Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.38f)),
                    ),
                ),
        )
        Icon(
            imageVector = MuzixIcons.MusicNote,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.20f),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(Spacing.md)
                .size(44.dp),
        )
        Text(
            text = genre,
            style = MuzixType.SectionTitle,
            color = Color.White,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(Spacing.md),
        )
    }
}
