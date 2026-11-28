package app.animix.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import app.animix.ui.theme.AniMixTheme
import app.animix.ui.theme.animateMotionFloatAsState

/**
 * Progress drawn along the outline of a rounded cell: a faint track all the way round and the watched
 * part in the accent, starting at the top centre and running clockwise with rounded ends. The head
 * carries a small bright point so even a few percent read as a start. Grows smoothly when it changes.
 */
@Composable
fun ProgressRim(progress: Float, shape: RoundedCornerShape, modifier: Modifier = Modifier) {
    val colors = AniMixTheme.colors
    val value by animateMotionFloatAsState(progress.coerceIn(0f, 1f), tween(600, easing = FastOutSlowInEasing))
    val measure = remember { PathMeasure() }
    val segment = remember { Path() }
    Canvas(modifier) {
        val stroke = 2.dp.toPx()
        val inset = stroke / 2
        val rect = Rect(Offset(inset, inset), Size(size.width - stroke, size.height - stroke))
        val radius = shape.topStart.toPx(size, this).coerceAtMost(rect.minDimension / 2) - inset
        val outline = roundedOutline(rect, radius.coerceAtLeast(0f))
        drawPath(outline, colors.outline, style = Stroke(stroke))
        measure.setPath(outline, false)
        val length = measure.length
        if (length <= 0f || value <= 0f) return@Canvas
        segment.reset()
        measure.getSegment(0f, length * value, segment, true)
        drawPath(segment, Brush.linearGradient(listOf(colors.accent.copy(alpha = 0.75f), colors.accent)), style = Stroke(stroke, cap = StrokeCap.Round))
        if (value < 1f) {
            val head = measure.getPosition(length * value)
            drawCircle(colors.accent.copy(alpha = 0.28f), radius = stroke * 2.2f, center = head)
            drawCircle(colors.accent, radius = stroke * 0.9f, center = head)
        }
    }
}

/** A rounded rectangle path that starts at the middle of the top edge and runs clockwise. */
private fun roundedOutline(rect: Rect, r: Float): Path = Path().apply {
    val left = rect.left; val top = rect.top; val right = rect.right; val bottom = rect.bottom
    moveTo(rect.center.x, top)
    lineTo(right - r, top)
    arcTo(Rect(right - 2 * r, top, right, top + 2 * r), -90f, 90f, false)
    lineTo(right, bottom - r)
    arcTo(Rect(right - 2 * r, bottom - 2 * r, right, bottom), 0f, 90f, false)
    lineTo(left + r, bottom)
    arcTo(Rect(left, bottom - 2 * r, left + 2 * r, bottom), 90f, 90f, false)
    lineTo(left, top + r)
    arcTo(Rect(left, top, left + 2 * r, top + 2 * r), 180f, 90f, false)
    close()
}
