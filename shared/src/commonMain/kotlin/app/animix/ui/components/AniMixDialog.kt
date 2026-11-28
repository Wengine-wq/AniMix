package app.animix.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.animix.ui.theme.AniMixTheme
import app.animix.ui.theme.LocalUiPerformance
import kotlinx.coroutines.launch

/**
 * The one dialog of AniMix: a raised plate with the shared rim that arrives from 94 % with a soft
 * spring and a short fade, so it lands rather than flashes. Content scrolls when the window is short.
 */
@Composable
fun AniMixDialog(onDismiss: () -> Unit, maxWidth: Dp = 420.dp, content: @Composable ColumnScope.() -> Unit) {
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        val motion = LocalUiPerformance.current.animations
        val scale = remember { Animatable(if (motion) 0.94f else 1f) }
        val alpha = remember { Animatable(if (motion) 0f else 1f) }
        LaunchedEffect(Unit) {
            launch { alpha.animateTo(1f, tween(160)) }
            scale.animateTo(1f, spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow))
        }
        val shape = AniMixTheme.shapes.large
        Column(
            Modifier.widthIn(max = maxWidth)
                .graphicsLayer { scaleX = scale.value; scaleY = scale.value; this.alpha = alpha.value }
                .clip(shape).background(AniMixTheme.colors.surfaceRaised).liquidSheen(0.6f).rim(shape, accent = false)
                .verticalScroll(rememberScrollState()).padding(20.dp),
            content = content,
        )
    }
}
