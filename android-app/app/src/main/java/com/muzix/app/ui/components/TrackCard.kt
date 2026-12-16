package com.muzix.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.muzix.app.data.youtube.YoutubeItem
import com.muzix.app.ui.theme.MuzixColors
import com.muzix.app.ui.theme.MuzixType
import com.muzix.app.ui.theme.Spacing

/**
 * Artwork-led card for horizontal shelves: the cover carries the identity, the
 * title and channel sit under it. Minimum 48dp touch target via the whole card.
 */
@Composable
fun TrackCard(
    song: YoutubeItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    playing: Boolean = false,
    width: Dp = 148.dp,
) {
    Column(
        modifier = modifier
            .width(width)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(bottom = Spacing.xs),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .shadow(
                    elevation = 10.dp,
                    shape = RoundedCornerShape(16.dp),
                    ambientColor = Color.Black,
                    spotColor = Color.Black,
                ),
        ) {
            Artwork(
                url = song.thumbnailUrl,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(16.dp)),
                corner = 16.dp,
            )
            if (playing) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MuzixColors.Bg.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Equalizer(playing = true, modifier = Modifier.size(28.dp))
                }
            }
        }
        Spacer(Modifier.height(Spacing.xs))
        Text(
            text = song.title,
            style = MuzixType.SongTitle,
            color = if (playing) MuzixColors.Accent else MuzixColors.TextPrimary,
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
    }
}
