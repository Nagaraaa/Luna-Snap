package me.rhunk.snapenhance.ui.manager

import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp

// Use Android's own feedback path. The system preference and the view's policy still apply.
@Composable
internal fun selectionTick(): () -> Unit {
    val view = LocalView.current
    val settings = LocalSky.current
    return {
        if (settings.haptics) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }
}

@Composable
internal fun FavoriteStar(pinned: Boolean, label: String) {
    val duration = if (LocalSky.current.animate) 185 else 0
    val size = animateFloatAsState(if (pinned) 1.14f else 1f, tween(duration), label = "Pin size")
    val tint = animateColorAsState(if (pinned) Luna.gold else Luna.muted.copy(.84f),
        tween(duration), label = "Pin color")
    Icon(if (pinned) Icons.Rounded.Star else Icons.Rounded.StarBorder, label,
        modifier = Modifier.size(22.dp).graphicsLayer {
            scaleX = size.value
            scaleY = size.value
        }, tint = tint.value)
}
