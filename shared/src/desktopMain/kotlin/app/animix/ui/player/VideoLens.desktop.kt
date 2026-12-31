package app.animix.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder

@Composable
internal actual fun rememberVideoLens(): ((Size) -> RenderEffect)? {
    val effect = remember { RuntimeEffect.makeForShader(VideoLensShader) }
    val builder = remember(effect) { RuntimeShaderBuilder(effect) }
    DisposableEffect(builder) { onDispose { builder.close(); effect.close() } }
    return remember(builder) {
        { size: Size ->
            builder.uniform("bounds", size.width, size.height)
            ImageFilter.makeRuntimeShader(builder, "picture", null).asComposeRenderEffect()
        }
    }
}
