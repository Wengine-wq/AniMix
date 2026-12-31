package app.animix.ui.components

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Density
import kotlin.math.roundToInt
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.animix.ui.theme.AniMixTheme
import io.github.itshedimisawi.vitro.Glass
import io.github.itshedimisawi.vitro.GlassAppearance
import io.github.itshedimisawi.vitro.GlassBackdrop
import io.github.itshedimisawi.vitro.glassBackdrop
import io.github.itshedimisawi.vitro.glassEffect
import io.github.itshedimisawi.vitro.rememberGlassBackdrop

private val LocalNavigationBackdrop = staticCompositionLocalOf<GlassBackdrop?> { null }

@Composable
actual fun NavigationOptics(enabled: Boolean, content: @Composable (Modifier) -> Unit) {
    val backdrop = if (enabled) rememberGlassBackdrop() else null
    CompositionLocalProvider(LocalNavigationBackdrop provides backdrop) {
        content(if (backdrop == null) Modifier else Modifier.glassBackdrop(backdrop))
    }
}

@Composable
internal actual fun Modifier.platformLiquidGlass(
    shape: Shape,
    tint: Color,
    blur: Dp,
    navigationRail: Boolean,
    interaction: MutableInteractionSource?,
    insideBackdrop: Boolean,
): Modifier? {
    if (insideBackdrop || LocalRecordedPage.current) return null
    val backdrop = LocalNavigationBackdrop.current ?: return null
    val roundedShape = shape as? CornerBasedShape ?: return null
    val colors = AniMixTheme.colors
    val material = if (navigationRail) Glass.Clear.copy(refractionHeight = 12.dp, refractionAmount = 5.dp,
        dispersion = 0.035f, brightness = 0f, saturation = 1f,
        highlightIntensity = if (colors.isDark) 0.72f else 0.48f, shadowOpacity = 0f)
    else Glass.Regular.copy(refractionHeight = 16.dp, refractionAmount = 8.dp, dispersion = 0.035f,
        brightness = if (colors.isDark) -0.08f else 0.01f, saturation = 1f, highlightIntensity = 0.53f, shadowOpacity = 0.14f)
    val glass = material.copy(
        appearance = if (colors.isDark) GlassAppearance.Dark else GlassAppearance.Light,
        blurRadius = blur,
        tint = tint,
        isInteractive = interaction != null && app.animix.ui.theme.LocalUiPerformance.current.animations,
    )
    return glassEffect(backdrop, glass, roundedShape, interactionSource = interaction)
}

@Composable
internal actual fun Modifier.navigationGlyphRefraction(bounds: (Int, Int, Density) -> Rect, amount: () -> Float): Modifier =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) navigationGlyphsApi33(bounds, amount) else this

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun Modifier.navigationGlyphsApi33(bounds: (Int, Int, Density) -> Rect, amount: () -> Float): Modifier {
    val shader = remember { RuntimeShader(NavigationGlyphShader) }
    return graphicsLayer {
        val lift = amount()
        val rect = if (lift > 0.001f) bounds(size.width.roundToInt(), size.height.roundToInt(), this) else Rect.Zero
        renderEffect = if (rect.isEmpty) null else {
            shader.setFloatUniform("lens", rect.center.x, rect.center.y, rect.width / 2f, rect.height / 2f)
            shader.setFloatUniform("lift", lift)
            RenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
        }
    }
}
