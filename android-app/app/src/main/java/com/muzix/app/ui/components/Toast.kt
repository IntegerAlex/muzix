package com.muzix.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.muzix.app.ui.theme.MuzixColors
import com.muzix.app.ui.theme.MuzixType
import com.muzix.app.ui.theme.Radius
import com.muzix.app.ui.theme.Spacing
import com.muzix.app.ui.theme.glassSurface
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.collect

sealed interface ToastMessage {
    data class Error(val text: String) : ToastMessage
    data class Success(val text: String) : ToastMessage
    data class Info(val text: String) : ToastMessage
}

/** Fire-and-forget toast source. Hold one per screen (or app) in a ViewModel. */
class ToastController {
    private val _messages = MutableSharedFlow<ToastMessage>(
        extraBufferCapacity = 8,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val messages: SharedFlow<ToastMessage> = _messages.asSharedFlow()

    fun show(message: ToastMessage) {
        _messages.tryEmit(message)
    }
}

/** Shows the latest message for 4 seconds, then fades it out. */
@Composable
fun ToastHost(controller: ToastController, modifier: Modifier = Modifier) {
    var current by remember { mutableStateOf<ToastMessage?>(null) }
    var visible by remember { mutableStateOf(false) }
    var generation by remember { mutableIntStateOf(0) }

    LaunchedEffect(controller) {
        controller.messages.collect { message ->
            current = message
            visible = true
            generation++
        }
    }
    LaunchedEffect(generation) {
        if (visible) {
            delay(4_000)
            visible = false
        }
    }

    Box(modifier = modifier, contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
        ) {
            current?.let { ToastRow(it) }
        }
    }
}

@Composable
private fun ToastRow(message: ToastMessage) {
    val text = when (message) {
        is ToastMessage.Error -> message.text
        is ToastMessage.Success -> message.text
        is ToastMessage.Info -> message.text
    }
    val icon: ImageVector = when (message) {
        is ToastMessage.Error -> Icons.Filled.Warning
        is ToastMessage.Success -> Icons.Filled.CheckCircle
        is ToastMessage.Info -> Icons.Filled.Info
    }
    val tint: Color = when (message) {
        is ToastMessage.Error -> MuzixColors.Danger
        is ToastMessage.Success -> MuzixColors.Accent
        is ToastMessage.Info -> MuzixColors.TextSecondary
    }

    Row(
        modifier = Modifier
            .padding(horizontal = Spacing.lg, vertical = Spacing.sm)
            .glassSurface(radius = Radius.lg)
            .padding(horizontal = Spacing.lg, vertical = Spacing.md)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = text,
            style = MuzixType.Metadata,
            color = MuzixColors.TextPrimary,
        )
    }
}
