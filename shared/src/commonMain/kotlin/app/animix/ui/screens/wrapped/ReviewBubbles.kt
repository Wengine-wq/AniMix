package app.animix.ui.screens.wrapped

import kotlin.math.min
import kotlin.math.sqrt
import kotlin.random.Random

internal data class ReviewBubble(val x: Float, val y: Float, val diameter: Float)

/** Stable placement in the available area. Sizes and coordinates use the same units as the bounds. */
internal fun reviewBubbles(width: Float, height: Float, weights: List<Int>, seed: Int): List<ReviewBubble> {
    val count = minOf(weights.size, 5)
    if (count == 0 || width <= 0f || height <= 0f) return emptyList()
    val shortest = min(width, height)
    val gap = min(8f, shortest * 0.035f)
    val largest = (weights.take(count).maxOrNull() ?: 1).coerceAtLeast(1)
    val sizes = weights.take(count).map { shortest * (0.23f + 0.20f * sqrt(it.coerceAtLeast(0).toFloat() / largest)) }
    for (attempt in 0..15) {
        val random = Random(seed + attempt)
        val scale = 1f - attempt * 0.035f
        val placed = mutableListOf<ReviewBubble>()
        for (size in sizes) {
            val diameter = size * scale
            var candidate: ReviewBubble? = null
            repeat(160) {
                if (candidate == null) {
                    val bubble = ReviewBubble(random.nextFloat() * (width - diameter), random.nextFloat() * (height - diameter), diameter)
                    if (placed.all { other ->
                        val dx = bubble.x + diameter / 2 - other.x - other.diameter / 2
                        val dy = bubble.y + diameter / 2 - other.y - other.diameter / 2
                        dx * dx + dy * dy >= ((diameter + other.diameter) / 2 + gap).let { it * it }
                    }) candidate = bubble
                }
            }
            if (candidate == null) break
            placed += candidate
        }
        if (placed.size == count) return placed
    }
    // Fit each circle inside a separate cell if the available area is unusually small.
    val columns = if (width >= height) 3 else 2
    val rows = (count + columns - 1) / columns
    val cellWidth = width / columns
    val cellHeight = height / rows
    return sizes.mapIndexed { i, size ->
        val diameter = minOf(size, (cellWidth - gap).coerceAtLeast(0f), (cellHeight - gap).coerceAtLeast(0f))
        ReviewBubble((i % columns + 0.5f) * cellWidth - diameter / 2, (i / columns + 0.5f) * cellHeight - diameter / 2, diameter)
    }
}
