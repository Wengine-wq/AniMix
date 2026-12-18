package app.animix.desktop

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.ImageComposeScene
import app.animix.core.ThemeMode
import app.animix.ui.components.LocalHaze
import app.animix.ui.components.glass
import app.animix.ui.components.navigationGlass
import app.animix.ui.navigation.Tab
import app.animix.ui.theme.AniMixTheme
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import org.jetbrains.skia.EncodedImageFormat
import java.io.File

/** Offline comparison of the real glass modifiers. No application services are started. */
fun main(args: Array<String>) {
    val target = File(args.single())
    renderComparison(target, ThemeMode.Dusk)
    renderComparison(File(target.parentFile, "${target.nameWithoutExtension}-light.png"), ThemeMode.Dawn)
}

private fun renderComparison(target: File, theme: ThemeMode) {
    val scene = ImageComposeScene(1280, 670, Density(1f)) {
        AniMixTheme(theme) { GlassComparison() }
    }
    try {
        // Give the backdrop capture and shader layers several frames to settle.
        repeat(90) {
            scene.render(System.nanoTime())
            Thread.sleep(16)
        }
        val image = scene.render(System.nanoTime()).encodeToData(EncodedImageFormat.PNG)
            ?: error("Could not encode glass comparison")
        target.parentFile.mkdirs()
        target.writeBytes(image.bytes)
        println("Glass comparison saved to ${target.absolutePath}")
    } finally {
        scene.close()
    }
}

@Composable
private fun Label(text: String, size: Int, color: Color, weight: FontWeight = FontWeight.Normal) {
    BasicText(text, style = TextStyle(color = color, fontSize = size.sp, fontWeight = weight))
}

@Composable
private fun GlassComparison() {
    val colors = AniMixTheme.colors
    Column(Modifier.fillMaxSize().background(colors.background).padding(36.dp)) {
        Label("ANIMIX   /   ПРЕВЬЮ МАТЕРИАЛОВ", 14, if (colors.isDark) colors.accent else colors.accentText, FontWeight.SemiBold)
        Spacer(Modifier.height(12.dp))
        Label("Жидкое стекло", 40, colors.textPrimary, FontWeight.Bold)
        Spacer(Modifier.height(5.dp))
        Label("Сравнение плавающей навигации на одинаковом фоне", 19, colors.textSecondary)
        Spacer(Modifier.height(28.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Column(Modifier.weight(1f)) {
                Label("Haze 2.1  /  базовый вариант", 22, colors.textPrimary, FontWeight.SemiBold)
                Spacer(Modifier.height(12.dp))
                PreviewPanel(cloudy = false)
            }
            Column(Modifier.weight(1f)) {
                Label("Cloudy 1.0 alpha  /  навигация", 22, colors.textPrimary, FontWeight.SemiBold)
                Spacer(Modifier.height(12.dp))
                PreviewPanel(cloudy = true)
            }
        }
        Spacer(Modifier.height(24.dp))
        Label("Макет фона создан для сравнения. Обе панели используют реальные модификаторы Compose.", 16, colors.textSecondary)
    }
}

@Composable
private fun PreviewPanel(cloudy: Boolean) {
    val haze = rememberHazeState()
    val shape = AniMixTheme.shapes.pill
    Box(Modifier.fillMaxWidth().height(390.dp).clip(RoundedCornerShape(22.dp))) {
        Box(Modifier.fillMaxSize().hazeSource(haze)) {
            HorizonArtwork()
            Column(Modifier.align(Alignment.TopStart).padding(24.dp)) {
                Label("HORIZON  /  01", 13, Color(0xFFFFC5D6), FontWeight.SemiBold)
                Spacer(Modifier.height(7.dp))
                Label("Последний свет", 28, Color.White, FontWeight.Bold)
            }
            Column(Modifier.align(Alignment.BottomStart).fillMaxWidth()) {
                Box(Modifier.padding(start = 24.dp, bottom = 10.dp)) {
                    Label("На этой неделе", 19, Color.White, FontWeight.SemiBold)
                }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 24.dp).height(150.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    repeat(4) { index -> PosterArtwork(index, Modifier.weight(1f).fillMaxHeight()) }
                }
            }
        }
        Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 25.dp).size(440.dp, 60.dp)) {
            CompositionLocalProvider(LocalHaze provides haze) {
                val surface = if (cloudy) Modifier.navigationGlass()
                    else Modifier.glass(AniMixTheme.shapes.pill, tint = 0.7f, lens = true)
                Box(Modifier.fillMaxSize().then(surface))
            }
            Row(Modifier.fillMaxSize().padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Tab.entries.forEachIndexed { index, tab ->
                    val selected = index == 0
                    Row(
                        Modifier.weight(if (selected) 2.3f else 1f).fillMaxHeight()
                            .then(if (selected) Modifier.background(AniMixTheme.colors.accentSoft, shape) else Modifier),
                        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val colors = AniMixTheme.colors
                        Icon(tab.icon, null, Modifier.size(22.dp), tint = if (selected) {
                            if (colors.isDark) colors.accent else colors.accentText
                        } else colors.textSecondary)
                        if (selected) {
                            Spacer(Modifier.width(6.dp))
                            Label(tab.label, 14, AniMixTheme.colors.accentText, FontWeight.Medium)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PosterArtwork(index: Int, modifier: Modifier) {
    val palettes = listOf(
        listOf(Color(0xFF355D83), Color(0xFF72B8C0), Color(0xFF233F63)),
        listOf(Color(0xFF8F455C), Color(0xFFF0A278), Color(0xFF583652)),
        listOf(Color(0xFF514A85), Color(0xFFAB91CD), Color(0xFF353058)),
        listOf(Color(0xFF43675B), Color(0xFF9DC291), Color(0xFF2D4943)),
    )
    Canvas(modifier.clip(RoundedCornerShape(12.dp))) {
        val colors = palettes[index]
        val w = size.width
        val h = size.height
        drawRect(Brush.verticalGradient(colors.take(2)))
        drawCircle(Color.White.copy(alpha = 0.6f), w * 0.16f, Offset(w * (0.32f + index * 0.12f), h * 0.3f))
        val ridge = Path().apply {
            moveTo(0f, h * 0.67f)
            lineTo(w * 0.28f, h * 0.42f)
            lineTo(w * 0.55f, h * 0.62f)
            lineTo(w * 0.79f, h * 0.38f)
            lineTo(w, h * 0.56f)
            lineTo(w, h); lineTo(0f, h); close()
        }
        drawPath(ridge, colors[2])
        for (line in 0 until 5) {
            val y = h * (0.72f + line * 0.05f)
            drawLine(Color.White.copy(alpha = 0.12f), Offset(0f, y), Offset(w, y - h * 0.1f), 1f)
        }
    }
}

@Composable
private fun HorizonArtwork() {
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        drawRect(Brush.verticalGradient(listOf(Color(0xFF29203D), Color(0xFFBA6179), Color(0xFFF6AB90), Color(0xFF442C54))))
        drawCircle(Color(0xFFFFD3AF), w * 0.075f, Offset(w * 0.74f, h * 0.34f))
        for (i in 0 until 36) {
            val x = ((i * 73 + 19) % 997) / 997f * w
            val y = ((i * 137 + 11) % 641) / 641f * h * 0.32f
            drawCircle(Color.White.copy(alpha = 0.55f), 1.1f, Offset(x, y))
        }
        fun ridge(level: Float, color: Color, phase: Float) {
            val path = Path().apply {
                moveTo(0f, h * level)
                cubicTo(w * 0.18f, h * (level - phase), w * 0.31f, h * (level + phase), w * 0.48f, h * (level - 0.05f))
                cubicTo(w * 0.65f, h * (level - phase), w * 0.78f, h * (level + phase), w, h * (level - 0.04f))
                lineTo(w, h); lineTo(0f, h); close()
            }
            drawPath(path, color)
        }
        ridge(0.55f, Color(0xFF825273), 0.19f)
        ridge(0.68f, Color(0xFF593D65), 0.16f)
        ridge(0.79f, Color(0xFF332B4D), 0.16f)
        ridge(0.92f, Color(0xFF211F36), 0.16f)
    }
}
