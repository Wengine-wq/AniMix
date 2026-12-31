package app.animix.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.animix.core.localDayIndex
import app.animix.data.library.LocalDay
import app.animix.data.library.dayToDate
import kotlinx.coroutines.delay

// The winter appearance has its own calendar, independent from access to the recap.
private const val WINTER_START_MONTH = 12
private const val WINTER_END_MONTH = 2

internal fun winterSeasonYear(today: LocalDay): Int? = when (today.month) {
    WINTER_START_MONTH -> today.year
    in 1..WINTER_END_MONTH -> today.year - 1
    else -> null
}

internal fun activeWinterTheme(selectedYear: Int?, season: Int?, reviewedYears: Set<Int>): Boolean =
    selectedYear != null && selectedYear == season && selectedYear in reviewedYears

@Composable
internal fun rememberWinterSeason(): Int? {
    val year by produceState(winterSeasonYear(dayToDate(localDayIndex()))) {
        while (true) {
            value = winterSeasonYear(dayToDate(localDayIndex()))
            delay(60_000)
        }
    }
    return year
}

@Composable
internal fun WinterSnow(modifier: Modifier, palette: AniMixColors = AniMixTheme.colors, animated: Boolean = true) {
    val performance = LocalUiPerformance.current
    if (performance.batterySaver) return
    val moving = performance.animations && animated
    val elapsed = produceState(0f, moving) {
        value = 0f
        if (moving) while (true) {
            delay(40)
            value += 0.04f
        }
    }
    Canvas(modifier) {
        if (size.minDimension <= 0f) return@Canvas
        val frost = if (palette.isDark) Color(0xFF8FBBF5) else Color(0xFF88B4F1)
        val snow = if (palette.isDark) Color(0xFFE9F7FF) else Color(0xFF709AC7)
        drawRect(Brush.radialGradient(listOf(frost.copy(alpha = if (palette.isDark) 0.22f else 0.26f), Color.Transparent),
            center = Offset(size.width * 0.86f, size.height * 0.12f), radius = size.maxDimension * 0.59f))
        val flakes = if (animated) 45 else 15
        for (index in 0 until flakes) {
            val seconds = elapsed.value
            val x = ((index * 0.618f + seconds * (0.004f + index % 3 * 0.001f)) % 1f) * size.width
            val y = ((index * 0.347f + seconds * (0.014f + index % 4 * 0.003f)) % 1f) * size.height
            val alpha = (if (palette.isDark) 0.24f else 0.17f) + index % 3 * 0.07f
            val radius = (0.75f + index % 4 * 0.40f).dp.toPx()
            drawCircle(snow.copy(alpha = alpha), radius, Offset(x, y))
        }
    }
}
