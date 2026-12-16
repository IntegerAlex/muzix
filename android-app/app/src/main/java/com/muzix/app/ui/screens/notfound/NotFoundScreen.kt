package com.muzix.app.ui.screens.notfound

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.muzix.app.ui.components.EmptyState
import com.muzix.app.ui.theme.MuzixColors

/** The `+not-found` screen: a link that points nowhere in the app. */
@Composable
fun NotFoundScreen(
    onHome: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MuzixColors.Bg),
        contentAlignment = Alignment.Center,
    ) {
        // Soft accent glow so the empty state feels intentional rather than blank.
        Box(
            Modifier
                .size(320.dp)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            MuzixColors.Accent.copy(alpha = 0.12f),
                            Color.Transparent,
                        ),
                    ),
                ),
        )
        EmptyState(
            title = "This page went off-key",
            message = "That link doesn't point anywhere in Muzix. Let's get you back to the music.",
            actionLabel = "Back to Home",
            onAction = onHome,
        )
    }
}
