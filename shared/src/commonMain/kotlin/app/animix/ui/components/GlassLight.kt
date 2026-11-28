package app.animix.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.sqrt

/** Where the light on glass comes from by default: the upper left, as in 1.3–1.4. */
val DefaultGlassLight = Offset(-0.7071f, -0.7071f)

/**
 * The direction light falls on glass from, as a unit vector in screen space. Rims read it while they
 * draw, so a moving light repaints the edges without recomposing anything.
 */
val LocalGlassLight = staticCompositionLocalOf<State<Offset>> { mutableStateOf(DefaultGlassLight) }

/**
 * Device tilt as two numbers in -1..1 (x: left–right, y: towards–away), relative to how the device is
 * held: a slow baseline follows the hand, so only movement moves the light. Null without a sensor.
 */
@Composable
internal expect fun rememberDeviceTilt(enabled: Boolean): State<Offset>?

/**
 * «Живой отблеск» (1.5): the light on glass edges follows the phone's tilt, or the cursor on a PC, and
 * eases back to the upper left at rest. [live] off, «Жидкое стекло» off or battery saving keep it still.
 */
@Composable
fun ProvideGlassLight(live: Boolean, content: @Composable () -> Unit) {
    val light = remember { mutableStateOf(DefaultGlassLight) }
    val tilt = rememberDeviceTilt(live)
    val pointer = remember { mutableStateOf(Offset.Zero) }
    val target = when {
        !live -> null
        tilt != null -> tilt
        else -> pointer
    }
    LaunchedEffect(target) {
        if (target == null) { light.value = DefaultGlassLight; return@LaunchedEffect }
        // Ease towards the wanted direction on the frame clock, and sleep once it is reached.
        snapshotFlow { target.value }.collect { _ ->
            var last = 0L
            while (true) {
                val wanted = direction(target.value)
                val current = light.value
                val delta = wanted - current
                if (delta.getDistance() < 0.002f) { light.value = wanted; break }
                withFrameNanos { now ->
                    val dt = if (last == 0L) 16f else ((now - last) / 1_000_000f).coerceIn(1f, 64f)
                    last = now
                    val k = 1f - kotlin.math.exp(-dt / 120f)
                    light.value = normalize(current + delta * k)
                }
            }
        }
    }
    val tracking = live && tilt == null
    Box(Modifier.fillMaxSize().then(if (tracking) Modifier.pointerInput(Unit) { trackPointer(pointer) } else Modifier)) {
        CompositionLocalProvider(LocalGlassLight provides light) { content() }
    }
}

private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.trackPointer(into: MutableState<Offset>) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val position = event.changes.firstOrNull()?.position ?: continue
            if (event.type == PointerEventType.Exit) { into.value = Offset.Zero; continue }
            val w = size.width.toFloat().coerceAtLeast(1f); val h = size.height.toFloat().coerceAtLeast(1f)
            into.value = Offset((position.x / w - 0.5f) * 2f, (position.y / h - 0.5f) * 2f)
        }
    }
}

/** Tilt or pointer (-1..1) to a light direction: the default upper left, swung by up to ~60°. */
private fun direction(input: Offset): Offset = normalize(DefaultGlassLight + Offset(input.x.coerceIn(-1f, 1f), input.y.coerceIn(-1f, 1f)) * 1.15f)

private fun normalize(value: Offset): Offset {
    val length = sqrt(value.x * value.x + value.y * value.y)
    return if (length < 0.0001f) DefaultGlassLight else Offset(value.x / length, value.y / length)
}
