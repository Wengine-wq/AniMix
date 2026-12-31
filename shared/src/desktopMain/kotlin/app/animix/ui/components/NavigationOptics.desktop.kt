package app.animix.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Density
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder
import kotlin.math.roundToInt
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.animix.ui.theme.AniMixTheme
import com.styropyr0.prismal.drawPlainPrismalGlass
import com.styropyr0.prismal.effects.applyPrismalGlassEffects
import com.styropyr0.prismal.shapes.PrismalCapsule
import com.styropyr0.prismal.shapes.PrismalRoundedRectangle
import com.styropyr0.prismal.sources.PrismalGlassLayer
import com.styropyr0.prismal.sources.prismalGlassLayer
import com.styropyr0.prismal.sources.rememberPrismalGlassLayer

private val LocalPrismalBackdrop = staticCompositionLocalOf<PrismalGlassLayer?> { null }

@Composable
actual fun NavigationOptics(enabled: Boolean, content: @Composable (Modifier) -> Unit) {
    val backdrop = if (enabled) rememberPrismalGlassLayer() else null
    CompositionLocalProvider(LocalPrismalBackdrop provides backdrop) {
        content(if (backdrop == null) Modifier else Modifier.prismalGlassLayer(backdrop))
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
    // Prismal samples a sibling's recording. A control on the recorded page would sample itself.
    if (insideBackdrop || LocalRecordedPage.current) return null
    val backdrop = LocalPrismalBackdrop.current ?: return null
    val density = LocalDensity.current
    val colors = AniMixTheme.colors
    val lensShape = when {
        shape == CircleShape || shape == AniMixTheme.shapes.pill -> PrismalCapsule()
        shape is RoundedCornerShape -> with(density) {
            PrismalRoundedRectangle(shape.topStart.toPx(Size.Zero, density).toDp())
        }
        else -> return null
    }
    // Keep Prismal's sampled optics and draw the shared AniMix rim via Compose.
    return rim(shape, accent = false).drawPlainPrismalGlass(
        backdrop = backdrop,
        shape = { lensShape },
        effects = {
            applyPrismalGlassEffects(
                density = density,
                adaptiveLuminance = false,
                luminance = if (colors.isDark) 0.25f else 0.75f,
                blurRadiusPx = blur.toPx(),
                refractionHeightPx = (if (navigationRail) 12.dp else 16.dp).toPx(),
                refractionAmountPx = (if (navigationRail) 5.dp else 8.dp).toPx(),
                brightness = if (navigationRail) 0f else if (colors.isDark) -0.16f else 0.01f,
                saturation = 1f,
                chromaticAberration = 0.035f,
                useVibrancy = false,
            )
        },
        onDrawSurface = { drawRect(tint) },
    )
}

@Composable
internal actual fun Modifier.navigationGlyphRefraction(bounds: (Int, Int, Density) -> Rect, amount: () -> Float): Modifier {
    val shader = remember { RuntimeEffect.makeForShader(NavigationGlyphShader) }
    val builder = remember(shader) { RuntimeShaderBuilder(shader) }
    DisposableEffect(builder) { onDispose { builder.close(); shader.close() } }
    return graphicsLayer {
        val lift = amount()
        val rect = if (lift > 0.001f) bounds(size.width.roundToInt(), size.height.roundToInt(), this) else Rect.Zero
        renderEffect = if (rect.isEmpty) null else {
            builder.uniform("lens", rect.center.x, rect.center.y, rect.width / 2f, rect.height / 2f)
            builder.uniform("lift", lift)
            ImageFilter.makeRuntimeShader(builder, "content", null).asComposeRenderEffect()
        }
    }
}
