package app.animix.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import org.jetbrains.skia.EncodedImageFormat
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.animix.core.ThemeMode
import app.animix.ui.components.Txt
import app.animix.ui.components.rim
import app.animix.ui.screens.wrapped.GenreBubbles
import app.animix.ui.screens.wrapped.Slide
import app.animix.ui.screens.wrapped.SlideContent
import app.animix.data.library.YearInReview
import app.animix.data.library.YearUsage
import app.animix.ui.theme.AniMixTheme
import java.io.File

/** Offline rendering of the actual responsive bubbles and rim modifier. */
fun main(args: Array<String>) {
    val target = File(args.single())
    for (theme in listOf(ThemeMode.Dusk, ThemeMode.Dawn)) {
        val scene = ImageComposeScene(1280, 760, Density(1f)) { AniMixTheme(theme) { ReviewComparison() } }
        try {
            repeat(90) { scene.render(System.nanoTime()); Thread.sleep(16) }
            val image = scene.render(System.nanoTime()).encodeToData(EncodedImageFormat.PNG) ?: error("PNG encoding failed")
            val file = if (theme == ThemeMode.Dusk) target else File(target.parentFile, "${target.nameWithoutExtension}-light.png")
            file.parentFile.mkdirs()
            file.writeBytes(image.bytes)
            println("Saved ${file.absolutePath}")
        } finally { scene.close() }
    }
    val story = ImageComposeScene(1280, 760, Density(1f)) { AniMixTheme(ThemeMode.Dusk) { StoryComparison() } }
    try {
        repeat(120) { story.render(System.nanoTime()); Thread.sleep(16) }
        val image = story.render(System.nanoTime()).encodeToData(EncodedImageFormat.PNG) ?: error("PNG encoding failed")
        File(target.parentFile, "horizon-story.png").writeBytes(image.bytes)
    } finally { story.close() }
}

@Composable
private fun StoryComparison() {
    val colors = AniMixTheme.colors
    val review = YearInReview(year = 2026, minutes = 5280, activeDays = 84, episodes = 174, titles = 26,
        longestStreak = 9, marathon = 5, marathonDay = null, bestMonth = 7, bestMonthMinutes = 870,
        minutesByMonth = listOf(240, 300, 410, 390, 520, 610, 870, 540, 420, 350, 320, 310),
        topTitles = emptyList(), topGenres = emptyList(), achievements = emptyList(),
        usage = YearUsage(hours = List(24) { if (it in 19..23) (it - 18) * 7000 else 3000 },
            firstPlayed = (1..18).associate { "title$it" to (20_400L + it * 12) }))
    Column(Modifier.fillMaxSize().background(colors.background).padding(36.dp)) {
        Txt("ANIMIX  /  1.6", AniMixTheme.type.label, color = colors.accentText)
        Txt("Сцены итогов года", AniMixTheme.type.display, color = colors.textPrimary)
        Txt("Демонстрационные данные", AniMixTheme.type.caption, color = colors.textSecondary)
        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            for (slide in listOf(Slide.Time, Slide.Discovery, Slide.Rhythm)) {
                Box(Modifier.weight(1f).height(560.dp).clip(AniMixTheme.shapes.large).background(colors.surface)
                    .rim(AniMixTheme.shapes.large, accent = false).padding(18.dp)) {
                    SlideContent(slide, review, {}, {})
                }
            }
        }
    }
}

@Composable
private fun ReviewComparison() {
    val colors = AniMixTheme.colors
    val type = AniMixTheme.type
    Column(Modifier.fillMaxSize().background(colors.background).padding(36.dp)) {
        Txt("ANIMIX  /  1.6", type.label, color = colors.accentText)
        Spacer(Modifier.height(8.dp))
        Txt("Итоги года", type.display, color = colors.textPrimary)
        Txt("Размещение жанров на телефоне и планшете", type.body, color = colors.textSecondary)
        Spacer(Modifier.height(24.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            BubblePanel("Телефон", Modifier.width(320.dp))
            BubblePanel("Планшет", Modifier.weight(1f))
        }
        Spacer(Modifier.height(24.dp))
        Txt("Грани стекла", type.heading, color = colors.textPrimary)
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            for (width in listOf(160, 300, 460)) {
                Box(Modifier.width(width.dp).height(56.dp).clip(AniMixTheme.shapes.pill)
                    .background(colors.surfaceGlass).rim(AniMixTheme.shapes.pill, accent = false), contentAlignment = Alignment.Center) {
                    Txt("${width} dp", type.label, color = colors.textPrimary)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Txt("Демонстрационные данные. Используются компоненты приложения.", type.caption, color = colors.textSecondary)
    }
}

@Composable
private fun BubblePanel(label: String, modifier: Modifier) {
    val colors = AniMixTheme.colors
    Column(modifier.height(340.dp).clip(AniMixTheme.shapes.large).background(colors.surface)
        .rim(AniMixTheme.shapes.large, accent = false).padding(16.dp)) {
        Txt(label, AniMixTheme.type.label, color = colors.textSecondary)
        Txt("Любимые жанры", AniMixTheme.type.heading, color = colors.textPrimary)
        Spacer(Modifier.height(10.dp))
        GenreBubbles(listOf("Фэнтези" to 12, "Экшен" to 9, "Драма" to 7, "Комедия" to 5, "Романтика" to 3),
            Modifier.fillMaxWidth().height(230.dp))
    }
}
