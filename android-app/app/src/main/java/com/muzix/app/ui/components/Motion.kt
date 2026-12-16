package com.muzix.app.ui.components

import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * True when the system "remove animations" accessibility setting is active
 * (`ANIMATOR_DURATION_SCALE` = 0). Animated components freeze at their end state
 * instead of disappearing, per `design.md`.
 *
 * ponytail: read once per composition, no ContentObserver, so toggling the
 * setting while the app is open applies on the next recreation. Add an observer
 * if live updates matter.
 */
@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) == 0f
    }
}
