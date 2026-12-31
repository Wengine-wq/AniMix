package app.animix.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import app.animix.core.AppIcon
import app.animix.resources.Res
import app.animix.resources.animix_mark
import org.jetbrains.compose.resources.painterResource

/** The rounded app icon in one of its four colourings: the Windows window icon, the picker and «О приложении». */
@Composable
fun appIconPainter(icon: AppIcon): Painter {
    val mark = painterResource(Res.drawable.animix_mark)
    val (light, dark, ink) = when (icon) {
        AppIcon.Classic -> Triple(Color(0xFF181C28), Color(0xFF181C28), Color.Unspecified)
        AppIcon.Dawn -> Triple(Color(0xFFFFF1F4), Color(0xFFF0ADC5), Color(0xFF903259))
        AppIcon.Ice -> Triple(Color(0xFFFFEFE7), Color(0xFFE5D5F9), Color(0xFF825981))
        AppIcon.Coal -> Triple(Color(0xFF244C91), Color(0xFF0B1530), Color(0xFFA6D8FF))
    }
    return remember(mark, light, dark, ink) {
        val fill = Brush.linearGradient(listOf(light, dark))
        val tint = ink.takeIf { it != Color.Unspecified }?.let { ColorFilter.tint(it) }
        object : Painter() {
            override val intrinsicSize = Size(256f, 256f)

            override fun DrawScope.onDraw() {
                drawRoundRect(fill, cornerRadius = CornerRadius(size.minDimension * 0.22f))
                val width = size.minDimension * 0.76f
                val height = width * mark.intrinsicSize.height / mark.intrinsicSize.width
                translate((size.width - width) / 2f, (size.height - height) / 2f) {
                    with(mark) { draw(Size(width, height), colorFilter = tint) }
                }
            }
        }
    }
}

/** The icon shown for [chosen] at [level]: Noon and Midnight open with their themes. */
fun AppIcon.at(level: Int): AppIcon = if (level >= unlockLevel) this else AppIcon.Classic
