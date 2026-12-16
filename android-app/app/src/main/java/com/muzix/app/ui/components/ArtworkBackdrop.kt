package com.muzix.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
import com.muzix.app.ui.theme.MuzixColors

/**
 * The signature music-app move: the current cover, blown up, blurred and scrimmed
 * so text stays readable on top. On API < 31 [blur] is a no-op, but the scrim keeps
 * it legible anyway.
 */
@Composable
fun ArtworkBackdrop(
    url: String?,
    modifier: Modifier = Modifier,
    scrim: Float = 1f,
) {
    Box(modifier) {
        Artwork(
            url = url,
            modifier = Modifier
                .fillMaxSize()
                .blur(48.dp),
            corner = 0.dp,
        )
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to MuzixColors.Bg.copy(alpha = 0.35f * scrim),
                        0.55f to MuzixColors.Bg.copy(alpha = 0.8f * scrim),
                        1f to MuzixColors.Bg,
                    ),
                ),
        )
    }
}
