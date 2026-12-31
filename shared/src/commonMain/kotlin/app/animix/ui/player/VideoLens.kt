package app.animix.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.RenderEffect

/** Refracts only the sampled picture. The playback controls are drawn on a separate layer. */
@Composable
internal expect fun rememberVideoLens(): ((Size) -> RenderEffect)?

internal const val VideoLensShader = """
    uniform shader picture;
    uniform float2 bounds;

    half4 main(float2 p) {
        float2 halfSize = bounds * 0.5;
        float radius = min(halfSize.x, halfSize.y);
        float2 axis = max(float2(0), halfSize - float2(radius));
        float2 local = p - halfSize;
        float2 edge = local - clamp(local, -axis, axis);
        float distanceFromEdge = radius - length(edge);
        float2 normal = edge / max(1.0, length(edge));
        float bevel = 1.0 - smoothstep(0.0, radius * 0.58, distanceFromEdge);
        float boundary = smoothstep(-1.0, radius * 0.17, distanceFromEdge);
        float bend = radius * 0.42 * bevel * boundary;
        float2 target = p - normal * bend - local * 0.055;
        float2 fringe = normal * (radius * 0.045 * bevel * boundary);
        half4 middle = picture.eval(target);
        half red = picture.eval(target + fringe).r;
        half blue = picture.eval(target - fringe).b;
        float light = clamp(dot(normal, float2(-0.62, -0.78)), 0.0, 1.0);
        float glint = light * bevel * boundary * 0.26;
        half3 color = mix(half3(red, middle.g, blue), half3(0.035, 0.05, 0.10), 0.49);
        return half4(mix(color, half3(0.77, 0.88, 1.0), glint), middle.a);
    }
"""
