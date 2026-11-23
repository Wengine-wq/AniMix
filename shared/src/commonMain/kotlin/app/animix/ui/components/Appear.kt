package app.animix.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import app.animix.ui.theme.LocalUiPerformance
import kotlinx.coroutines.delay

/**
 * A block of a page that fades in and rises 12 dp the first time it is shown, [order] × 40 ms after the
 * first one, so the shelves of a page arrive in a quiet cascade instead of all at once. [seen] remembers
 * what was already shown: scrolling back, switching tabs or a pull to refresh shows it at once. With
 * animations off it is simply there. Taken from CineMix 1.0.8.
 */
@Composable
fun Appear(key: String, order: Int, seen: MutableSet<String>, content: @Composable () -> Unit) {
    if (!LocalUiPerformance.current.animations) { content(); return }
    val first = remember(key) { seen.add(key) }
    if (!first) { content(); return }
    val progress = remember(key) { Animatable(0f) }
    LaunchedEffect(key) {
        delay(order.coerceIn(0, 8) * 40L)
        progress.animateTo(1f, tween(340, easing = FastOutSlowInEasing))
    }
    Box(Modifier.graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * 12.dp.toPx()
    }) { content() }
}
