package app.animix.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * The AniMix icon set: thin rounded outlines on a 24 grid (Lucide-style geometry),
 * so every icon in the app shares one stroke weight.
 */
object AniMixIcons {
    val Pulse = outline("Pulse", "M2 12h4l3-7 5 14 3-7h5")
    val Grip = outline("Grip", "M9 5h.01M15 5h.01M9 12h.01M15 12h.01M9 19h.01M15 19h.01")
    val Battery = outline("Battery", "M3 7h15a1 1 0 0 1 1 1v8a1 1 0 0 1-1 1H3a1 1 0 0 1-1-1V8a1 1 0 0 1 1-1zM22 10v4M6 10v4M10 10v4")
    val Home = outline("Home", "M3 10.5 12 3l9 7.5V19a2 2 0 0 1-2 2h-4v-6H9v6H5a2 2 0 0 1-2-2z")
    val Catalog = outline(
        "Catalog",
        "M5 4h4a1 1 0 0 1 1 1v4a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V5a1 1 0 0 1 1-1z" +
            "M15 4h4a1 1 0 0 1 1 1v4a1 1 0 0 1-1 1h-4a1 1 0 0 1-1-1V5a1 1 0 0 1 1-1z" +
            "M5 14h4a1 1 0 0 1 1 1v4a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1v-4a1 1 0 0 1 1-1z" +
            "M15 14h4a1 1 0 0 1 1 1v4a1 1 0 0 1-1 1h-4a1 1 0 0 1-1-1v-4a1 1 0 0 1 1-1z",
    )
    val Heart = outline(
        "Heart",
        "M19 14c1.49-1.46 3-3.21 3-5.5A5.5 5.5 0 0 0 16.5 3c-1.76 0-3 .5-4.5 2-1.5-1.5-2.74-2-4.5-2" +
            "A5.5 5.5 0 0 0 2 8.5c0 2.3 1.5 4.05 3 5.5l7 7z",
    )
    val Download = outline("Download", "M12 4v11M7 10l5 5 5-5M5 20h14")
    val User = outline("User", "M12 12a4 4 0 1 0 0-8 4 4 0 1 0 0 8zM4.5 21a7.5 7.5 0 0 1 15 0")
    val Search = outline("Search", "M11 4a7 7 0 1 0 0 14 7 7 0 1 0 0-14zM20 20l-3.8-3.8")
    val Back = outline("Back", "M15 18l-6-6 6-6")
    val ChevronRight = outline("ChevronRight", "M9 18l6-6-6-6")
    val ChevronUp = outline("ChevronUp", "M6 15l6-6 6 6")
    val ChevronDown = outline("ChevronDown", "M6 9l6 6 6-6")
    val Close = outline("Close", "M18 6 6 18M6 6l12 12")
    val Refresh = outline("Refresh", "M20 12a8 8 0 1 1-2.34-5.66L20 8.5M20 4v4.5h-4.5")
    val Bookmark = outline("Bookmark", "M18 21l-6-4-6 4V5a2 2 0 0 1 2-2h8a2 2 0 0 1 2 2z")
    val Bell = outline("Bell", "M6 8a6 6 0 0 1 12 0c0 7 3 9 3 9H3s3-2 3-9M10.3 21a1.94 1.94 0 0 0 3.4 0")
    val Moon = outline("Moon", "M20 14.5A8 8 0 1 1 9.5 4a6.5 6.5 0 0 0 10.5 10.5z")
    val Sun = outline(
        "Sun",
        "M12 8a4 4 0 1 0 0 8 4 4 0 1 0 0-8zM12 2v2M12 20v2M4.93 4.93l1.41 1.41M17.66 17.66l1.41 1.41" +
            "M2 12h2M20 12h2M6.34 17.66l-1.41 1.41M19.07 4.93l-1.41 1.41",
    )
    val Monitor = outline("Monitor", "M4 4h16a1 1 0 0 1 1 1v10a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V5a1 1 0 0 1 1-1zM8 20h8M12 16v4")
    val More = outline("More", "M5 12h.01M12 12h.01M19 12h.01")
    val Lock = outline("Lock", "M5 11h14a2 2 0 0 1 2 2v7a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-7a2 2 0 0 1 2-2zM7 11V7a5 5 0 0 1 10 0v4")
    val Menu = outline("Menu", "M4 6h16M4 12h16M4 18h16")
    val Settings = outline(
        "Settings",
        "M12.22 2h-.44a2 2 0 0 0-2 2v.18a2 2 0 0 1-1 1.73l-.43.25a2 2 0 0 1-2 0l-.15-.08a2 2 0 0 0-2.73.73l-.22.38" +
            "a2 2 0 0 0 .73 2.73l.15.1a2 2 0 0 1 1 1.72v.51a2 2 0 0 1-1 1.74l-.15.09a2 2 0 0 0-.73 2.73l.22.38" +
            "a2 2 0 0 0 2.73.73l.15-.08a2 2 0 0 1 2 0l.43.25a2 2 0 0 1 1 1.73V20a2 2 0 0 0 2 2h.44a2 2 0 0 0 2-2v-.18" +
            "a2 2 0 0 1 1-1.73l.43-.25a2 2 0 0 1 2 0l.15.08a2 2 0 0 0 2.73-.73l.22-.39a2 2 0 0 0-.73-2.73l-.15-.08" +
            "a2 2 0 0 1-1-1.74v-.5a2 2 0 0 1 1-1.74l.15-.09a2 2 0 0 0 .73-2.73l-.22-.38a2 2 0 0 0-2.73-.73l-.15.08" +
            "a2 2 0 0 1-2 0l-.43-.25a2 2 0 0 1-1-1.73V4a2 2 0 0 0-2-2zM12 9a3 3 0 1 0 0 6 3 3 0 1 0 0-6z",
    )
    val Sliders = outline("Sliders", "M4 6h9M17 6h3M15 4v4M4 12h3M11 12h9M9 10v4M4 18h11M19 18h1M17 16v4")
    val Mic = outline(
        "Mic",
        "M12 3a3 3 0 0 0-3 3v6a3 3 0 0 0 6 0V6a3 3 0 0 0-3-3zM19 11a7 7 0 0 1-14 0M12 18v3",
    )
    val Clock = outline("Clock", "M12 3a9 9 0 1 0 0 18 9 9 0 1 0 0-18zM12 7v5l3 2")
    val Share = outline("Share", "M12 3v12M8 7l4-4 4 4M5 12v7a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2v-7")
    val Filter = outline("Filter", "M4 6h16M7 12h10M10 18h4")
    val Trophy = outline(
        "Trophy",
        "M8 21h8M12 17v4M7 4h10v5a5 5 0 0 1-10 0zM7 6H4v1a3 3 0 0 0 3 3M17 6h3v1a3 3 0 0 1-3 3",
    )
    val History = outline("History", "M3 12a9 9 0 1 0 3-6.7L3 8M3 3v5h5M12 7v5l3 2")
    val Info = outline("Info", "M12 3a9 9 0 1 0 0 18 9 9 0 1 0 0-18zM12 11v6M12 7h.01")
    val Help = outline(
        "Help",
        "M12 3a9 9 0 1 0 0 18 9 9 0 1 0 0-18zM9.5 9.5a2.5 2.5 0 1 1 3.5 2.3c-.6.3-1 .9-1 1.6v.6M12 17h.01",
    )
    val HeartFilled = filled(
        "HeartFilled",
        "M19 14c1.49-1.46 3-3.21 3-5.5A5.5 5.5 0 0 0 16.5 3c-1.76 0-3 .5-4.5 2-1.5-1.5-2.74-2-4.5-2" +
            "A5.5 5.5 0 0 0 2 8.5c0 2.3 1.5 4.05 3 5.5l7 7z",
    )
    val Check = outline("Check", "M5 12.5l4.5 4.5L19 7.5")
    val Play = filled("Play", "M8 5.6v12.8a1.1 1.1 0 0 0 1.66.95l10.3-6.4a1.1 1.1 0 0 0 0-1.9L9.66 4.65A1.1 1.1 0 0 0 8 5.6z")
    val Pause = filled("Pause", "M7.5 5h2.6a1 1 0 0 1 1 1v12a1 1 0 0 1-1 1H7.5a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1zM13.9 5h2.6a1 1 0 0 1 1 1v12a1 1 0 0 1-1 1h-2.6a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1z")
    val Next = filled("Next", "M5.5 6.1v11.8a1 1 0 0 0 1.53.85L15.5 13.4v4.1a1.25 1.25 0 0 0 2.5 0v-11a1.25 1.25 0 0 0-2.5 0v4.1L7.03 5.25A1 1 0 0 0 5.5 6.1z")
    val SeekBack = outline("SeekBack", "M4 12a8 8 0 1 0 2.34-5.66L4 8.5M4 4v4.5h4.5")
    val SeekForward = outline("SeekForward", "M20 12a8 8 0 1 1-2.34-5.66L20 8.5M20 4v4.5h-4.5")
    val Expand = outline("Expand", "M4 9V4h5M20 9V4h-5M4 15v5h5M20 15v5h-5")
    val Collapse = outline("Collapse", "M9 4v5H4M15 4v5h5M9 20v-5H4M15 20v-5h5")
    val Volume = outline("Volume", "M4 9.5h3.5L12 5.5v13l-4.5-4H4zM16 9a4 4 0 0 1 0 6M18.5 6.5a7.5 7.5 0 0 1 0 11")
    val Muted = outline("Muted", "M4 9.5h3.5L12 5.5v13l-4.5-4H4zM16.5 9.5l5 5M21.5 9.5l-5 5")
    val SkipAhead = outline("SkipAhead", "M5 6.5l6 5.5-6 5.5M12.5 6.5l6 5.5-6 5.5")
    val Fill = outline("Fill", "M3 8V4h4M21 8V4h-4M3 16v4h4M21 16v4h-4M7 8h10v8H7z")
    val Fit = outline("Fit", "M3 8V4h4M21 8V4h-4M3 16v4h4M21 16v4h-4M9.5 10h5v4h-5z")
    val Trash = outline("Trash", "M4 7h16M10 11v6M14 11v6M5.5 7l.9 12a2 2 0 0 0 2 1.8h7.2a2 2 0 0 0 2-1.8l.9-12M9 7V4.5h6V7")
    val Retry = outline("Retry", "M4 12a8 8 0 0 1 13.66-5.66L20 8.5M20 4v4.5h-4.5M20 12a8 8 0 0 1-13.66 5.66L4 15.5M4 20v-4.5h4.5")
    val Wifi = outline("Wifi", "M2.5 8.8a14 14 0 0 1 19 0M5.5 12.2a9.5 9.5 0 0 1 13 0M8.7 15.5a5 5 0 0 1 6.6 0M12 19h.01")
    val Flame = outline("Flame", "M12 3c.8 3.4 4.6 5.3 4.6 9.7a4.6 4.6 0 0 1-9.2 0c0-2.1 1-3.7 2.2-4.8.2 1.7.9 2.7 2 3.2-.1-3 .4-5.6.4-8.1z")
    val Palette = outline("Palette", "M12 3a9 9 0 1 0 0 18c1 0 1.6-.8 1.6-1.6 0-.9-.6-1.3-.6-2.1 0-.9.7-1.6 1.6-1.6H17a4 4 0 0 0 4-4C21 6.8 17 3 12 3zM7.5 12.5h.01M9.5 8h.01M14.5 8h.01")
    val Star = filled(
        "Star",
        "M12 2.8l2.83 5.73 6.32.92-4.57 4.46 1.08 6.3L12 17.24l-5.66 2.97 1.08-6.3-4.57-4.46 6.32-.92z",
    )
    val StarOutline = outline("StarOutline", "M12 2.8l2.83 5.73 6.32.92-4.57 4.46 1.08 6.3L12 17.24l-5.66 2.97 1.08-6.3-4.57-4.46 6.32-.92z")
    val Edit = outline("Edit", "M16 4a2.8 2.8 0 0 1 4 4L8 20l-6 2 2-6zM14 6l4 4M4 16l4 4")
    /** A small window in the corner of a large one: «картинка в картинке». */
    val PictureInPicture = outline("PictureInPicture", "M20 11V6a1 1 0 0 0-1-1H4a1 1 0 0 0-1 1v12a1 1 0 0 0 1 1h6M14 14h7v6h-7z")
    val Speed = outline("Speed", "M12 13l4-4M4.5 18a9 9 0 1 1 15 0M12 13h.01")
    val Sparkle = outline("Sparkle", "M12 3l1.8 5.2L19 10l-5.2 1.8L12 17l-1.8-5.2L5 10l5.2-1.8zM19 16l.7 1.8 1.8.7-1.8.7L19 21l-.7-1.8-1.8-.7 1.8-.7z")
    val Gift = outline("Gift", "M4 11h16v9a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1zM3 7h18v4H3zM12 7v14M12 7S10.5 3 8 3a2 2 0 0 0 0 4M12 7s1.5-4 4-4a2 2 0 0 1 0 4")
    val Compass = outline("Compass", "M12 3a9 9 0 1 0 0 18 9 9 0 1 0 0-18zM15.5 8.5l-2 5-5 2 2-5z")
    val Phone = outline("Phone", "M8 2.5h8a2 2 0 0 1 2 2v15a2 2 0 0 1-2 2H8a2 2 0 0 1-2-2v-15a2 2 0 0 1 2-2zM11 18.5h2")
    val CloudOff = outline("CloudOff", "M3 3l18 18M9.2 5.6A6 6 0 0 1 17.6 10h.4a4 4 0 0 1 2.6 7M17 19H7a5 5 0 0 1-1.7-9.7")
    val Qr = outline("Qr", "M4 4h6v6H4zM14 4h6v6h-6zM4 14h6v6H4zM14 14h2.5v2.5H14zM18.5 14H20M14 18.5h2.5M18.5 18.5H20V20")
    val Sync = outline("Sync", "M4 12a8 8 0 0 1 13.7-5.6L20 8.5M20 4v4.5h-4.5M20 12a8 8 0 0 1-13.7 5.6L4 15.5M4 20v-4.5h4.5")
    val Link = outline("Link", "M10 14a4 4 0 0 0 5.66 0l3-3a4 4 0 0 0-5.66-5.66l-1 1M14 10a4 4 0 0 0-5.66 0l-3 3a4 4 0 0 0 5.66 5.66l1-1")
    val Bulb = outline("Bulb", "M9 18h6M10 21h4M12 3a6 6 0 0 0-3.5 10.9c.6.5 1 1.2 1 2.1h5c0-.9.4-1.6 1-2.1A6 6 0 0 0 12 3z")
    val Layers = outline("Layers", "M12 3l9 5-9 5-9-5zM3 13l9 5 9-5")
    val Calendar = outline("Calendar", "M5 5h14a1 1 0 0 1 1 1v13a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1zM4 10h16M8 3v4M16 3v4")
    val Image = outline("Image","M4 3h16a1 1 0 0 1 1 1v16a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1zM3 16l6-6 4 4 3-3 5 5M16 7h.01")

    private fun outline(name: String, path: String, stroke: Float = 1.7f) =
        ImageVector.Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .addPath(
                pathData = addPathNodes(path),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = stroke,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            .build()

    private fun filled(name: String, path: String) =
        ImageVector.Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .addPath(pathData = addPathNodes(path), fill = SolidColor(Color.Black))
            .build()
}
