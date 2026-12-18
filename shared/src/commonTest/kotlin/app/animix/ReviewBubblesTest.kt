package app.animix

import app.animix.ui.screens.wrapped.reviewBubbles
import kotlin.test.*

class ReviewBubblesTest {
    @Test fun bubblesFitWithoutOverlappingOnPhonesAndTablets() {
        for ((width, height) in listOf(280f to 230f, 740f to 230f, 1100f to 350f, 230f to 740f, 24f to 19f)) {
            for (seed in 0..50) for (count in 1..5) {
                val weights = List(count) { 10 - it * 2 }
                val bubbles = reviewBubbles(width, height, weights, seed)
                assertEquals(count, bubbles.size)
                assertEquals(bubbles, reviewBubbles(width, height, weights, seed))
                for ((i, a) in bubbles.withIndex()) {
                    assertTrue(a.x >= -0.01f && a.y >= -0.01f && a.x + a.diameter <= width + 0.01f && a.y + a.diameter <= height + 0.01f)
                    for (b in bubbles.drop(i + 1)) {
                        val dx = a.x + a.diameter / 2 - b.x - b.diameter / 2
                        val dy = a.y + a.diameter / 2 - b.y - b.diameter / 2
                        assertTrue(dx * dx + dy * dy + 0.01f >= ((a.diameter + b.diameter) / 2).let { it * it })
                    }
                }
            }
        }
    }
}
