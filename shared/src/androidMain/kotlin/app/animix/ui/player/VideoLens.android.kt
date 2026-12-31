package app.animix.ui.player

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect

@Composable
internal actual fun rememberVideoLens(): ((Size) -> RenderEffect)? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) rememberRuntimeLens() else null

@Composable
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun rememberRuntimeLens(): (Size) -> RenderEffect = remember {
    val shader = RuntimeShader(VideoLensShader)
    return@remember { size: Size ->
        shader.setFloatUniform("bounds", size.width, size.height)
        android.graphics.RenderEffect.createRuntimeShaderEffect(shader, "picture").asComposeRenderEffect()
    }
}
