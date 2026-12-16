package com.muzix.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.muzix.app.ui.theme.MuzixColors
import com.muzix.app.ui.theme.Radius

private val ArtworkFallback = Brush.linearGradient(
    listOf(MuzixColors.SurfaceElevated, MuzixColors.SurfaceIcon),
)

/**
 * Square-ish artwork with a Coil crossfade. When [url] is null, blank, or fails
 * to load, the gradient fallback with a muted note stays visible underneath.
 */
@Composable
fun Artwork(
    url: String?,
    modifier: Modifier = Modifier,
    corner: Dp = Radius.sm,
) {
    val context = LocalContext.current
    val request = remember(url, context) {
        url?.takeIf { it.isNotBlank() }?.let {
            ImageRequest.Builder(context).data(it).crossfade(true).build()
        }
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(corner))
            .background(ArtworkFallback),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = MuzixIcons.MusicNote,
            contentDescription = null,
            tint = MuzixColors.TextMuted,
            modifier = Modifier.fillMaxSize(0.45f),
        )
        if (request != null) {
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
