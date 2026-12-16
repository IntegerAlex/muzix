package com.muzix.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.muzix.app.ui.theme.GlassVariant
import com.muzix.app.ui.theme.Radius
import com.muzix.app.ui.theme.Spacing
import com.muzix.app.ui.theme.glassSurface

/**
 * The core surface primitive from `design.md`. [GlassVariant.Elevated] is the
 * solid card used on content screens; [GlassVariant.Glass] is the translucent
 * navigation-layer surface. Reuses [glassSurface] from the theme.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    variant: GlassVariant = GlassVariant.Elevated,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .glassSurface(radius = Radius.xl, variant = variant)
            .padding(Spacing.lg),
        content = content,
    )
}
