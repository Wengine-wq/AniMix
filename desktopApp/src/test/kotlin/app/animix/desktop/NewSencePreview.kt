package app.animix.desktop

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.animix.NewSenseNavigation
import app.animix.core.ThemeMode
import app.animix.model.Anime
import app.animix.model.AnimeKind
import app.animix.ui.components.Chip
import app.animix.ui.components.NavigationOptics
import app.animix.ui.components.ProgressLine
import app.animix.ui.components.SectionHeader
import app.animix.ui.navigation.Tab
import app.animix.ui.screens.home.HeroCarousel
import app.animix.ui.screens.home.HomeTopBar
import app.animix.ui.theme.AniMixTheme
import org.jetbrains.skia.EncodedImageFormat
import java.io.File

fun main(args: Array<String>) {
    val directory = File(args.first()).apply { mkdirs() }
    render(directory.resolve("new-sence-blueberry.png"), 390, 844, ThemeMode.Dusk)
    render(directory.resolve("new-sence-glacier.png"), 390, 844, ThemeMode.Dawn)
    render(directory.resolve("new-sence-noon.png"), 390, 844, ThemeMode.Ice)
    render(directory.resolve("new-sence-midnight.png"), 390, 844, ThemeMode.Coal)
    render(directory.resolve("new-sence-windows.png"), 1120, 800, ThemeMode.Dusk)
    render(directory.resolve("new-sence-winter-light.png"), 390, 844, ThemeMode.Dawn, winter = true)
    render(directory.resolve("new-sence-winter-dark.png"), 390, 844, ThemeMode.Dusk, winter = true)
    val slow = probeLens(slow = true, recording = args.getOrNull(1)?.let { path -> File(path).apply { mkdirs() } })
    val fast = probeLens(slow = false)
    check(slow.first.contentEquals(fast.first)) { "The same lens position must render identically during slow and fast drags" }
    check(!slow.first.contentEquals(slow.second)) { "Pausing at the same lens position must restore crisp glyphs" }
    directory.resolve("new-sence-pill-motion.png").writeBytes(slow.first)
    directory.resolve("new-sence-pill-still.png").writeBytes(slow.second)
}

private fun probeLens(slow: Boolean, recording: File? = null): Pair<ByteArray, ByteArray> {
    var selected by mutableStateOf(Tab.Home)
    val scene = ImageComposeScene(390, 116, Density(1f)) {
        AniMixTheme(ThemeMode.Dusk) {
            NavigationOptics(enabled = true) { source ->
                Box(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize().then(source).background(AniMixTheme.colors.surface))
                    NewSenseNavigation(selected, { selected = it }, Modifier.align(Alignment.BottomCenter))
                }
            }
        }
    }
    try {
        var index = 0
        fun frames(count: Int) {
            repeat(count) {
                scene.render(System.nanoTime()).use { frame ->
                    if (recording != null) frame.encodeToData(EncodedImageFormat.PNG)!!.use {
                        recording.resolve("%03d.png".format(index++)).writeBytes(it.bytes)
                    }
                }
                Thread.sleep(16)
            }
        }
        fun pointer(event: PointerEventType, x: Float) = scene.sendPointerEvent(
            event, Offset(x, 78f), buttons = PointerButtons(isPrimaryPressed = event != PointerEventType.Release),
            button = if (event != PointerEventType.Move) PointerButton.Primary else null,
        )
        fun capture() = scene.render(System.nanoTime()).use { frame ->
            frame.encodeToData(EncodedImageFormat.PNG)!!.use { it.bytes }
        }
        frames(20)
        pointer(PointerEventType.Press, 52f)
        frames(30)
        pointer(PointerEventType.Move, 71f)
        frames(2)
        if (slow) for (x in 77..147 step 5) {
            pointer(PointerEventType.Move, x.toFloat())
            frames(2)
        }
        pointer(PointerEventType.Move, 151f)
        frames(2)
        val moving = capture()
        frames(10)
        val still = capture()
        if (recording != null) {
            for (x in 156..246 step 5) {
                pointer(PointerEventType.Move, x.toFloat())
                frames(2)
            }
            pointer(PointerEventType.Release, 246f)
            frames(40)
        }
        return moving to still
    } finally { scene.close() }
}

private fun render(target: File, width: Int, height: Int, mode: ThemeMode, winter: Boolean = false) {
    var selected by mutableStateOf(Tab.Home)
    var backgroundClicks = 0
    var featuredTitle = titles.first()
    val scene = ImageComposeScene(width, height, Density(1f)) {
        AniMixTheme(mode, winter = winter) { HomePreview(selected, { selected = it }, { backgroundClicks++ }, { featuredTitle = it }) }
    }
    try {
        repeat(24) {
            scene.render(System.nanoTime()).close()
            Thread.sleep(16)
        }
        scene.render(System.nanoTime()).use { frame ->
            (frame.encodeToData(EncodedImageFormat.PNG) ?: error("PNG encoding failed")).use {
                target.writeBytes(it.bytes)
            }
        }
        if (width == 390 && mode == ThemeMode.Dusk && !winter) {
            val y = height - 38f
            fun pointer(event: PointerEventType, x: Float, atY: Float = y) = scene.sendPointerEvent(
                event, Offset(x, atY), buttons = PointerButtons(isPrimaryPressed = event != PointerEventType.Release),
                button = if (event != PointerEventType.Move) PointerButton.Primary else null,
            )
            pointer(PointerEventType.Press, 195f, 546f)
            pointer(PointerEventType.Release, 195f, 546f)
            repeat(30) {
                scene.render(System.nanoTime()).close()
                Thread.sleep(16)
            }
            check(featuredTitle == titles[1]) { "Choosing the next card must bring its own title to the front, got ${featuredTitle.id}" }
            pointer(PointerEventType.Press, 52f)
            repeat(12) {
                scene.render(System.nanoTime()).close()
                Thread.sleep(12)
            }
            scene.render(System.nanoTime()).use { frame ->
                (frame.encodeToData(EncodedImageFormat.PNG) ?: error("Lift frame encoding failed")).use {
                    target.resolveSibling("new-sence-pill-lift.png").writeBytes(it.bytes)
                }
            }
            pointer(PointerEventType.Move, 72f)
            pointer(PointerEventType.Move, 183f)
            repeat(5) {
                scene.render(System.nanoTime()).close()
                Thread.sleep(12)
            }
            check(selected == Tab.Home) { "Dragging should preview the lens without changing tabs" }
            scene.render(System.nanoTime()).use { frame ->
                (frame.encodeToData(EncodedImageFormat.PNG) ?: error("Drag frame encoding failed")).use {
                    target.resolveSibling("new-sence-pill-drag.png").writeBytes(it.bytes)
                }
            }
            pointer(PointerEventType.Move, 283f)
            pointer(PointerEventType.Release, 283f)
            repeat(24) {
                scene.render(System.nanoTime()).close()
                Thread.sleep(16)
            }
            check(selected == Tab.Downloads) { "Dragging must reach the last tab in the main capsule" }
            pointer(PointerEventType.Press, 124f)
            pointer(PointerEventType.Release, 124f)
            repeat(6) { scene.render(System.nanoTime()).close() }
            check(selected == Tab.Catalog) { "A click over overlapping content must select the catalog" }
            pointer(PointerEventType.Press, 347f)
            pointer(PointerEventType.Release, 347f)
            repeat(6) { scene.render(System.nanoTime()).close() }
            check(selected == Tab.Profile) { "The round button must select the profile tab" }
            check(backgroundClicks == 0) { "Clicks and drags must stay in the navigation layer" }
        }
    } finally { scene.close() }
    println("Saved ${target.absolutePath}")
}

private val titles = listOf("Огни полярной ночи", "Там, где спят облака", "Утро над заливом")
    .mapIndexed { index, title ->
        Anime.placeholder(index).copy(title = title, kind = AnimeKind.Tv, year = 2026, score = 8.6 - index * 0.3)
    }

@Composable
private fun HomePreview(selected: Tab, onSelect: (Tab) -> Unit, onBackgroundClick: () -> Unit, onShow: (Anime) -> Unit) {
    val colors = AniMixTheme.colors
    NavigationOptics(enabled = true) { opticalSource ->
        Box(Modifier.fillMaxSize()) {
            Column(
                Modifier.fillMaxSize().then(opticalSource)
                    .background(Brush.verticalGradient(listOf(colors.surface, colors.background)))
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                HomeTopBar()
                HeroCarousel(titles, onOpen = {}, onShown = onShow, poster = { item, modifier -> PreviewArt(item.id, modifier) })
                Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Онгоинги", "Новинки", "Фильмы").forEach { Chip(it, selected = false, onClick = {}) }
                }
                SectionHeader("Продолжить просмотр", Modifier.fillMaxWidth().padding(horizontal = 20.dp))
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    titles.take(2).forEach { item ->
                        Box(Modifier.weight(1f).aspectRatio(1.7f).clip(AniMixTheme.shapes.medium)) {
                            PreviewArt(item.id, Modifier.fillMaxSize())
                            ProgressLine(if (item.id == 0) 0.6f else 0.3f,
                                Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(10.dp))
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    titles.forEach { item ->
                        PreviewArt(item.id, Modifier.weight(1f).aspectRatio(0.7f).clip(AniMixTheme.shapes.medium))
                    }
                }
                Spacer(Modifier.height(84.dp))
            }
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(80.dp).clickable(onClick = onBackgroundClick))
            NewSenseNavigation(selected, onSelect, Modifier.align(Alignment.BottomCenter))
        }
    }
}

@Composable
private fun PreviewArt(index: Int, modifier: Modifier) {
    val colors = listOf(Color(0xFF5966AE), Color(0xFF925E99), Color(0xFF508899))
    Box(modifier.background(Brush.verticalGradient(listOf(colors[index], Color(0xFF151B35))))) {
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(Color(0x50FDF3FF), size.width * 0.34f, center.copy(y = size.height * 0.36f))
        }
    }
}
