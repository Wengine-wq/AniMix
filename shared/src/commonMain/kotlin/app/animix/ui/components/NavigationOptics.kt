package app.animix.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp

/** Provides the modifier for the content layer sampled by the platform navigation renderer. */
@Composable
expect fun NavigationOptics(enabled: Boolean, content: @Composable (Modifier) -> Unit)

internal val LocalRecordedPage = staticCompositionLocalOf { false }

@Composable
internal expect fun Modifier.platformLiquidGlass(
    shape: Shape,
    tint: Color,
    blur: Dp,
    navigationRail: Boolean = false,
    interaction: MutableInteractionSource? = null,
    insideBackdrop: Boolean = false,
): Modifier?

/** Processes only the row's glyphs; neither the glass plate nor the screen is in the input layer. */
@Composable
internal expect fun Modifier.navigationGlyphRefraction(bounds: (Int, Int, Density) -> Rect, amount: () -> Float): Modifier

internal const val NavigationGlyphShader = """
    uniform shader content;
    uniform float4 lens;
    uniform float lift;

    half4 main(float2 p) {
        float2 local = p - lens.xy;
        float radius = min(lens.z, lens.w);
        float2 spine = max(float2(0.0), lens.zw - float2(radius));
        float2 crossSection = local - clamp(local, -spine, spine);
        float depth = radius - length(crossSection);
        if (depth <= 0.0) return content.eval(p);
        // The middle is nearly flat. The rounded sides pull details outwards along the local normal.
        float edgeFade = smoothstep(0.0, 0.10 * radius, depth);
        float bevel = 1.0 - smoothstep(0.0, 0.46 * radius, depth);
        float2 normal = crossSection / max(1.0, length(crossSection));
        float strength = bevel * sqrt(1.0 - 0.64 * bevel * bevel) * edgeFade;
        float2 samplePoint = p - lift * (0.026 * local * edgeFade + normal * (0.29 * radius * strength));
        float2 fringe = normal * (0.048 * radius * bevel * bevel * edgeFade * lift);
        half4 r = content.eval(samplePoint + fringe);
        half4 g = content.eval(samplePoint);
        half4 b = content.eval(samplePoint - fringe);
        half alpha = max(max(r.a, g.a), b.a);
        return mix(g, half4(r.r, g.g, b.b, alpha), 0.48 * lift);
    }
"""
