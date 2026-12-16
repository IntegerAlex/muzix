package com.muzix.app.ui.screens.lyrics

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.muzix.app.ui.components.rememberReducedMotion
import com.muzix.app.ui.theme.MuzixColors
import com.muzix.app.ui.theme.MuzixType
import com.muzix.app.ui.theme.Radius
import com.muzix.app.ui.theme.Spacing

/**
 * Synchronized lyrics: the active line is the showpiece (24sp bold, near-white,
 * animated highlight) while inactive lines sit quieter at 40% opacity. The list
 * keeps the active line centered, auto-scroll pauses while the user drags, and
 * tapping a line seeks to it. Shows an empty state for null or blank lyrics.
 *
 * The caller owns the height; pass a bounded [modifier] (e.g. `height(180.dp)`)
 * when nesting this inside another scrollable container.
 */
@Composable
fun LyricsPanel(
    lyrics: String?,
    positionMs: Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val lines = remember(lyrics) { LrcParser.parse(lyrics) }

    if (lines.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .heightIn(min = 72.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "No lyrics available",
                style = MuzixType.Metadata,
                color = MuzixColors.TextMuted,
            )
        }
        return
    }

    val activeIndex = remember(lines, positionMs) {
        lines.indexOfLast { it.timeMs <= positionMs }
    }
    val listState = rememberLazyListState()
    val reducedMotion = rememberReducedMotion()
    // Height of an inactive line plus its padding, used before the active one is measured.
    val estimatedLineHeight = with(LocalDensity.current) { 36.dp.roundToPx() }

    LaunchedEffect(activeIndex, lines, reducedMotion) {
        // ponytail: no 3s cooldown after a manual scroll; a drag simply skips the
        // auto-scroll for the current line and the next line change resumes it.
        if (activeIndex >= 0 && !listState.isScrollInProgress) {
            val viewport = listState.layoutInfo.viewportSize.height
            val itemHeight = listState.layoutInfo.visibleItemsInfo
                .firstOrNull { it.index == activeIndex }?.size
                ?: estimatedLineHeight
            // Scroll so the active line's center lands on the viewport's center.
            val centeredOffset = if (viewport > 0) itemHeight / 2 - viewport / 2 else 0
            if (reducedMotion) {
                listState.scrollToItem(activeIndex, centeredOffset)
            } else {
                listState.animateScrollToItem(activeIndex, centeredOffset)
            }
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(vertical = Spacing.xxl),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        itemsIndexed(
            items = lines,
            key = { index, line -> "$index:${line.timeMs}" },
        ) { index, line ->
            LyricLineRow(
                text = line.text,
                active = index == activeIndex,
                reducedMotion = reducedMotion,
                onClick = { onSeek(line.timeMs) },
            )
        }
    }
}

/**
 * One lyric line. Font size, opacity, weight and the leading accent bar all
 * interpolate from the same animated highlight, so a line change glides instead
 * of snapping. Layout changes are the point here: the active line genuinely grows.
 */
@Composable
private fun LyricLineRow(
    text: String,
    active: Boolean,
    reducedMotion: Boolean,
    onClick: () -> Unit,
) {
    val highlight by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = if (reducedMotion) {
            snap()
        } else {
            tween(durationMillis = 320, easing = FastOutSlowInEasing)
        },
        label = "lyricHighlight",
    )

    val fontSize = (18f + 6f * highlight).sp
    val lineAlpha = 0.4f + 0.6f * highlight
    val barHeight = (16f + 8f * highlight).dp

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.md))
            .clickable(
                role = Role.Button,
                onClickLabel = "Seek to $text",
                onClick = onClick,
            )
            .padding(horizontal = Spacing.sm, vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(barHeight)
                .clip(CircleShape)
                .background(MuzixColors.Accent.copy(alpha = highlight)),
        )
        Spacer(Modifier.width(Spacing.sm))
        Text(
            text = text,
            fontSize = fontSize,
            lineHeight = (fontSize.value * 1.3f).sp,
            letterSpacing = (-0.2).sp,
            fontWeight = if (highlight > 0.5f) FontWeight.Bold else FontWeight.Normal,
            color = MuzixColors.TextPrimary.copy(alpha = lineAlpha),
        )
    }
}
