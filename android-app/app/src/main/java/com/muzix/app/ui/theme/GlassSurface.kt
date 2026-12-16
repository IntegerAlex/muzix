package com.muzix.app.ui.theme

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Two surface variants from `design.md`: content cards vs navigation glass. */
enum class GlassVariant { Elevated, Glass }

/**
 * The core surface primitive.
 *
 * - [GlassVariant.Glass] on API 31+: translucent dark base with the blue glass
 *   tint and a border, matching the Android implementation in `design.md`.
 * - API < 31 (or [transparent] = false): solid [MuzixColors.SurfaceElevated].
 * - [GlassVariant.Elevated] is always the solid card surface.
 *
 * ponytail: a bare Modifier cannot sample the pixels painted behind it, so true
 * backdrop blur needs a captured backdrop (a Haze-style shared GraphicsLayer
 * threaded through the nav host). The RN design intentionally shipped Android
 * without real blur (`blurMethod="none"`), so this port keeps that behavior and
 * upgrades to `hazeEffect` when the player sheets need it.
 */
fun Modifier.glassSurface(
    radius: Dp = Radius.xl,
    variant: GlassVariant = GlassVariant.Glass,
    transparent: Boolean = true,
): Modifier = composed {
    val shape = remember(radius) { RoundedCornerShape(radius) }
    val canBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val glass = variant == GlassVariant.Glass && transparent && canBlur

    val surface = this
        .then(if (glass) Modifier.shadow(6.dp, shape) else Modifier)
        .clip(shape)
        .background(if (glass) MuzixColors.GlassAndroidDarkBase else MuzixColors.SurfaceElevated)
        .then(
            if (glass) {
                Modifier.drawBehind { drawRect(MuzixColors.GlassBlueTint) }
            } else {
                Modifier
            },
        )
        .border(1.dp, MuzixColors.Border, shape)

    surface
}

/** Text input surface tokens (`INPUT_BG` / resting and focused borders). */
fun Modifier.inputSurface(
    radius: Dp = Radius.lg,
    focused: Boolean = false,
): Modifier = composed {
    val shape = remember(radius) { RoundedCornerShape(radius) }
    clip(shape)
        .background(MuzixColors.InputBg)
        .border(1.dp, if (focused) MuzixColors.InputBorderFocus else MuzixColors.InputBorder, shape)
}
