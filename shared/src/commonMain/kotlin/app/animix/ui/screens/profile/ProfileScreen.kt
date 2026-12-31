package app.animix.ui.screens.profile

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.animix.AppGraph
import app.animix.data.achievements.AchievementProgress
import app.animix.data.library.*
import app.animix.ui.components.*
import app.animix.ui.icons.AniMixIcons
import app.animix.ui.navigation.Navigator
import app.animix.ui.navigation.Route
import app.animix.ui.navigation.Tab
import app.animix.ui.theme.AniMixMotion
import app.animix.ui.theme.AniMixTheme
import kotlin.time.Instant

@Composable
fun ProfileScreen(graph: AppGraph, navigator: Navigator, contentPadding: PaddingValues) {
    val library by graph.library.state.collectAsState()
    val achievements by graph.achievements.progress.collectAsState()
    val stats = remember(library) { library.stats() }
    val level by graph.level.collectAsState()
    val badge = achievements.firstOrNull { it.unlocked && it.achievement.id == library.profile.badgeAchievementId }
    val design = profileDesign(library.profile.design)
    // The page takes its mood from the person's own banner (or avatar), blurred behind the plates.
    app.animix.Ambient(library.profile.banner?.url ?: library.profile.avatar?.url)
    Box(Modifier.fillMaxSize()) {
    if (design != null) ProfileDesignLayer(design, Modifier.fillMaxWidth().height(132.dp), animated = false)
    ScreenColumn(contentPadding) {
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Txt("Профиль", AniMixTheme.type.display, modifier = Modifier.weight(1f))
            IconCircle(AniMixIcons.Edit, { navigator.push(Route.EditProfile()) }, contentDescription = "Редактировать профиль")
            Spacer(Modifier.width(8.dp))
            // Notifications live in the menu; the menu button carries their unread count, so the header
            // keeps two actions and nothing is offered twice. New episodes reach guests too.
            val notices by graph.notifier.notices.collectAsState()
            val unread = notices.count { !it.read }
            Box {
                IconCircle(AniMixIcons.Menu, { navigator.push(Route.Menu) },
                    contentDescription = if (unread > 0) "Меню. Новых уведомлений: $unread" else "Меню")
                if (unread > 0) CountBadge(unread, Modifier.align(Alignment.TopEnd).offset(x = 3.dp, y = (-3).dp))
            }
        }
        Spacer(Modifier.height(20.dp))
        // Editing is the pencil in the header; a tap on one's own avatar is not a hidden second way in.
        // Presence was the server's; a local profile shows no «в сети».
        ProfileIdentity(library.profile, badge,
            onBadge = { navigator.push(Route.Achievements) }, level = level, prominent = true)
        Spacer(Modifier.height(24.dp))
        Txt("Мои просмотры", AniMixTheme.type.heading, Modifier.padding(bottom = 10.dp))
        GlassPlate {
            ProfileStats(listOf(
                StatItem(profileHours(stats.totalMinutes), "часов в AniMix"),
                StatItem(stats.episodes.toString(), "серий"),
                StatItem(stats.completed.toString(), "завершено"),
                StatItem(achievements.count { it.unlocked }.toString(), "наград") { navigator.push(Route.Achievements) },
            ))
        }
        Spacer(Modifier.height(24.dp))
        val collection: @Composable (Modifier) -> Unit = { modifier ->
            GlassPlate(modifier) { CollectionDistribution(library, onOpen = { navigator.select(Tab.Lists) }) }
        }
        val activity: @Composable (Modifier) -> Unit = { modifier ->
            Column(modifier.fillMaxWidth().padding(4.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Txt("Активность", AniMixTheme.type.heading, modifier = Modifier.weight(1f))
                    if (stats.streak > 0) {
                        Icon(AniMixIcons.Flame, null, Modifier.size(16.dp), tint = AniMixTheme.colors.accentText)
                        Spacer(Modifier.width(6.dp))
                        Txt("${stats.streak} ${profileDaysWord(stats.streak)} подряд", AniMixTheme.type.caption)
                    } else Txt("14 дней", AniMixTheme.type.caption)
                }
                Spacer(Modifier.height(12.dp))
                if (stats.lastDays.all { it == 0 }) {
                    Txt("Здесь появятся ваши просмотры за последние 14 дней.", AniMixTheme.type.caption)
                } else {
                    ActivityChart(stats.lastDays)
                    if (stats.bestStreak > 1) Txt("Рекорд за всё время · ${stats.bestStreak} ${profileDaysWord(stats.bestStreak)}",
                        AniMixTheme.type.micro, modifier = Modifier.padding(top = 8.dp))
                }
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale
            if (maxWidth >= 620.dp && fontScale <= 1.15f) {
                Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    collection(Modifier.weight(1.15f))
                    activity(Modifier.weight(1f))
                }
            } else Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
                collection(Modifier)
                activity(Modifier)
            }
        }
        if (stats.topGenres.isNotEmpty()) {
            Spacer(Modifier.height(24.dp))
            Column(Modifier.fillMaxWidth()) {
                Txt("Любимые жанры", AniMixTheme.type.heading)
                Spacer(Modifier.height(12.dp))
                GenreTaste(stats.topGenres)
            }
        }
    }
    }
}

/** Groups related profile information on the same surface on both local and online profiles. */
@Composable
internal fun GlassPlate(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().background(AniMixTheme.colors.surfaceRaised, AniMixTheme.shapes.large)
        .padding(16.dp), content = content)
}
@Composable
internal fun ProfileIdentity(profile: LocalProfile, badge: AchievementProgress?, onEdit: (() -> Unit)? = null, onBadge: (() -> Unit)? = null,
    level: ProfileLevel? = null, online: Boolean? = null, lastSeenAt: Long? = null, prominent: Boolean = false) {
    val colors = AniMixTheme.colors
    val avatarInteraction = remember { MutableInteractionSource() }
    val badgeInteraction = remember { MutableInteractionSource() }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wide = maxWidth >= 600.dp
        val avatarSize = if (wide) 104.dp else 88.dp
        val bannerHeight = if (wide) 184.dp else if (prominent) 148.dp else 128.dp
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth().height(bannerHeight + avatarSize / 2), contentAlignment = Alignment.BottomCenter) {
                ProfileBanner(profile.banner, Modifier.align(Alignment.TopCenter).fillMaxWidth().height(bannerHeight),
                    design = profileDesign(profile.design))
                ProfileAvatar(profile, avatarSize, level = level, animatedFrame = true,
                    clickModifier = if (onEdit == null) Modifier else Modifier
                        .semantics { contentDescription = "Изменить аватар и оформление профиля" }
                        .clickable(avatarInteraction, indication = androidx.compose.foundation.LocalIndication.current,
                            role = Role.Button, onClick = onEdit)
                        .focusOutline(avatarInteraction, CircleShape))
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Txt(profile.name, if (prominent) AniMixTheme.type.title else AniMixTheme.type.heading,
                    maxLines = 2, align = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.weight(1f, fill = false))
                if (badge != null) {
                    Box(Modifier.size(40.dp).then(if (colors.isDark) Modifier else Modifier.clip(CircleShape)
                        .background(colors.accentStrong.copy(alpha = 0.18f)))
                        .semantics { contentDescription = "Значок профиля: ${badge.achievement.name}" }
                        .then(if (onBadge == null) Modifier else Modifier.clip(CircleShape)
                            .clickable(badgeInteraction, indication = androidx.compose.foundation.LocalIndication.current,
                                role = Role.Button, onClick = onBadge)
                            .focusOutline(badgeInteraction, CircleShape)), contentAlignment = Alignment.Center) {
                        AchievementIcon(badge.achievement, true, 28.dp)
                    }
                }
            }
            profile.handle?.takeIf { it.isNotBlank() }?.let {
                Txt("@$it", AniMixTheme.type.caption, color = colors.textSecondary)
            }
            if (online == true || lastSeenAt != null) PresenceLine(online, lastSeenAt, Modifier.padding(top = 4.dp))
            if (profile.about.isNotBlank()) {
                Spacer(Modifier.height(12.dp))
                Txt(profile.about, AniMixTheme.type.body, color = colors.textSecondary,
                    modifier = Modifier.widthIn(max = 600.dp).padding(horizontal = 4.dp),
                    align = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
    }
}

@Composable
internal fun ProfileBanner(media: ProfileMedia?, modifier: Modifier = Modifier, design: ProfileDesign? = null) {
    val colors = AniMixTheme.colors
    val model = remember(media) { media?.imageModel() }
    Box(modifier.clip(AniMixTheme.shapes.large).background(colors.surfaceRaised)) {
        // Without a photo of one's own, the chosen design is the cover: the level reward is seen in full.
        if (design != null && model == null) ProfileDesignLayer(design, Modifier.fillMaxSize(), animated = true, fade = false)
        // The default cover uses the existing palette, also serving as the failed-image fallback.
        else Canvas(Modifier.fillMaxSize()) {
            drawRect(colors.accentSoft)
            val horizon = Path().apply {
                moveTo(0f, size.height * 0.85f)
                cubicTo(size.width * 0.3f, size.height * 0.05f, size.width * 0.65f, size.height * 1.1f, size.width, size.height * 0.35f)
                lineTo(size.width, size.height); lineTo(0f, size.height); close()
            }
            drawPath(horizon, colors.accent.copy(alpha = 0.09f))
        }
        if (model != null) {
            RemoteImage(model, Modifier.fillMaxSize(), shape = AniMixTheme.shapes.large, placeholder = false)
            // A banner photo used to hide the design: on a phone only thin strips around it were left. The
            // design now lies over the photo too, light at the top and full by the edge where the name begins.
            // The photo itself is never veiled or dimmed: the design's lines and petals lie over it, nothing else.
            if (design != null) ProfileDesignLayer(design, Modifier.fillMaxSize(), animated = true, fade = false, overPhoto = true)
        }
    }
}

@Composable
internal fun ProfileAvatar(profile: LocalProfile, size: Dp, modifier: Modifier = Modifier, level: ProfileLevel? = null,
    clickModifier: Modifier = Modifier, animatedFrame: Boolean = false) {
    val colors = AniMixTheme.colors
    val model = remember(profile.avatar) { profile.avatar?.imageModel() }
    Box(modifier.size(size)) {
        Box(Modifier.fillMaxSize().then(clickModifier).clip(CircleShape).background(colors.background).padding(5.dp)) {
            Box(Modifier.fillMaxSize().clip(CircleShape).background(colors.accentGradient), contentAlignment = Alignment.Center) {
                val initial = profile.name.firstOrNull { it.isLetterOrDigit() }?.uppercase()
                if (initial != null) Txt(initial, AniMixTheme.type.title, color = colors.onAccent)
                else Icon(AniMixIcons.User, null, Modifier.size(32.dp), tint = colors.onAccent)
                if (model != null) RemoteImage(model, Modifier.fillMaxSize(), shape = CircleShape, placeholder = false)
            }
        }
        if (level != null) LevelRing(level, Modifier.matchParentSize())
        // The level-20 reward sits just outside the ring, in the style of the page design.
        ProfileFrameLayer(profileDesign(profile.frame), Modifier.matchParentSize(), animated = animatedFrame)
    }
}

/**
 * Experience as a ring in the avatar's frame, filled from the top, with the level in a small
 * bubble on the ring. No XP numbers: the ring is the progress to the next level.
 */
@Composable
private fun LevelRing(level: ProfileLevel, modifier: Modifier) {
    val colors = AniMixTheme.colors
    val fraction by app.animix.ui.theme.animateMotionFloatAsState(level.fraction, androidx.compose.animation.core.tween(AniMixMotion.Page))
    val percent = (level.fraction * 100).toInt()
    Box(modifier.semantics { contentDescription = "Уровень ${level.level}, до следующего уровня пройдено $percent %" }) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 3.dp.toPx()
            val inset = 2.5.dp.toPx()
            val arc = Size(size.width - inset * 2, size.height - inset * 2)
            val topLeft = Offset(inset, inset)
            drawArc(colors.outline, 0f, 360f, false, topLeft, arc, style = Stroke(stroke))
            if (fraction > 0f) drawArc(colors.accent, -90f, 360f * fraction, false, topLeft, arc,
                style = Stroke(stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round))
        }
        Box(Modifier.align(Alignment.TopCenter).offset(y = (-9).dp).clip(AniMixTheme.shapes.pill)
            .background(colors.background).padding(2.dp).clip(AniMixTheme.shapes.pill)
            .background(colors.accentStrong)
            .padding(horizontal = 8.dp, vertical = 1.dp), contentAlignment = Alignment.Center) {
            Txt("${level.level}", AniMixTheme.type.label, color = colors.onSolidAccent, maxLines = 1)
        }
    }
}

/** 12 345 → "12 345" with a narrow no-break space, as Russian typography groups thousands. */
internal fun groupThousands(value: Long): String = value.toString().reversed().chunked(3).joinToString(" ").reversed()

/** One number of a profile: the value, its label and, for friends, where a tap leads. */
internal data class StatItem(val value: String, val label: String, val onClick: (() -> Unit)? = null)

/**
 * The profile's numbers. Thousands get a narrow space ("2 249"); all values share one size — the largest
 * at which every value fits its column whole — so no number looks louder than another or wraps. On a
 * narrow screen or with large text the four become a 2 × 2 grid so labels keep whole words.
 */
@Composable
internal fun ProfileStats(items: List<StatItem>) {
    if (items.isEmpty()) return
    val density = androidx.compose.ui.platform.LocalDensity.current
    val colors = AniMixTheme.colors
    val type = AniMixTheme.type
    val measurer = rememberTextMeasurer()
    val shown = items.map { item -> item.value.toLongOrNull()?.takeIf { it >= 1000 }?.let(::groupThousands) ?: item.value }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val gap = 12.dp
        val fourWidth = with(density) { ((maxWidth - gap * (items.size - 1)) / items.size).roundToPx() }
        val singleRow = shown.all { measurer.measure(it, type.heading, softWrap = false, maxLines = 1).size.width <= fourWidth } &&
            items.all { measurer.measure(it.label, type.micro, softWrap = false, maxLines = 1).size.width <= fourWidth }
        val columns = if (singleRow) items.size else minOf(2, items.size)
        val columnWidth = (maxWidth - gap * (columns - 1)) / columns
        val columnPixels = with(density) { columnWidth.roundToPx() }
        val style = listOf(type.title, type.heading, type.subheading).firstOrNull { candidate ->
            shown.all { measurer.measure(it, candidate, softWrap = false, maxLines = 1).size.width <= columnPixels }
        } ?: type.body
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            items.indices.chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap, Alignment.CenterHorizontally)) {
                    row.forEach { index ->
                        val item = items[index]
                        Column(Modifier.width(columnWidth)
                            .then(if (item.onClick != null) Modifier.clickable(role = Role.Button, onClick = item.onClick) else Modifier),
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            Txt(shown[index], style, maxLines = 1, align = TextAlign.Center,
                                color = if (item.onClick != null) colors.accentText else colors.textPrimary)
                            Spacer(Modifier.height(4.dp))
                            Txt(item.label, type.micro, align = TextAlign.Center)
                        }
                    }
                }
            }
        }
    }
}
@Composable
internal fun CollectionDistribution(library: LibraryData, onOpen: (() -> Unit)?) =
    CollectionDistribution(ListStatus.entries.associateWith { status -> library.entries.values.count { it.status == status } }, onOpen)

/** The status ring with its legend; a friend's page passes the counts from their summary. */
@Composable
internal fun CollectionDistribution(byStatus: Map<ListStatus, Int>, onOpen: (() -> Unit)?) {
    val colors = AniMixTheme.colors
    val statuses = listOf(ListStatus.Watching, ListStatus.Completed, ListStatus.Planned, ListStatus.OnHold, ListStatus.Dropped)
    val counts = statuses.map { byStatus[it] ?: 0 }
    val total = counts.sum()
    // One family with the activity bars: the accent and its lighter steps for what is watched and planned,
    // quiet neutrals for what is put aside. The legend names every colour; the numbers carry the meaning.
    val palette = if (colors.isDark) listOf(colors.accent, Color(0xFF8ACDBB), Color(0xFFCAB6F3), Color(0xFFCA9DB8), Color(0xFF808D9B))
        else listOf(colors.accent, Color(0xFF477E6D), Color(0xFF74619C), Color(0xFF9B577D), Color(0xFF69717D))
    var filled by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { filled = true }
    val grow by app.animix.ui.theme.animateMotionFloatAsState(if (filled && total > 0) 1f else 0f, androidx.compose.animation.core.tween(AniMixMotion.Page * 2))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Txt(app.animix.ui.navigation.Tab.Lists.label, AniMixTheme.type.heading, modifier = Modifier.weight(1f))
        // Lists are edited where they live: the «Списки» tab, one tap from here.
        // The total is in the ring; the corner only offers to open the lists.
        if (onOpen != null) MoreChip("Открыть", onOpen)
    }
    Spacer(Modifier.height(20.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        Box(Modifier.size(112.dp).semantics { contentDescription = "Всего в списках: $total" }, contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize().padding(4.dp)) {
                val stroke = 12.dp.toPx()
                val diameter = size.minDimension - stroke
                val origin = Offset(stroke / 2, stroke / 2)
                // The quiet track under the segments; alone it is the empty collection.
                drawArc(colors.outline.copy(alpha = if (total == 0) 1f else 0.5f), 0f, 360f, false, origin, Size(diameter, diameter), style = Stroke(stroke))
                // Rounded ends reach half a stroke past the arc, so every segment is drawn that much shorter
                // on both sides, plus a small gap: neighbours end as round bars and never touch.
                val cap = Math.toDegrees((stroke / 2 / (diameter / 2)).toDouble()).toFloat()
                val gap = Math.toDegrees((2.5.dp.toPx() / (diameter / 2)).toDouble()).toFloat()
                val shown = counts.count { it > 0 }
                // Tiny statuses keep a visible dot; the rest share what is left of the circle.
                val least = if (shown > 1) cap * 2 + gap else 0f
                val spare = 360f - least * shown
                var start = -90f
                if (total > 0) counts.forEachIndexed { index, count ->
                    if (count == 0) return@forEachIndexed
                    val angle = if (shown == 1) 360f else least + count.toFloat() / total * spare
                    val sweep = if (shown == 1) 360f else (angle - gap - cap * 2).coerceAtLeast(0.1f)
                    drawArc(palette[index], start + (if (shown == 1) 0f else gap / 2 + cap), sweep * grow, false,
                        origin, Size(diameter, diameter), style = Stroke(stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round))
                    start += angle
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Txt(total.toString(), AniMixTheme.type.title)
                Txt("в списках", AniMixTheme.type.micro)
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            statuses.forEachIndexed { index, status ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(palette[index]))
                    Spacer(Modifier.width(8.dp))
                    Txt(status.label, AniMixTheme.type.caption, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    Txt(counts[index].toString(), AniMixTheme.type.label)
                }
            }
        }
    }
}

@Composable
internal fun ActivityChart(minutes: List<Int>) {
    val colors = AniMixTheme.colors
    val max = (minutes.maxOrNull() ?: 0).coerceAtLeast(1)
    // The bars rise once when the plate appears, as the collection ring fills.
    var risen by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { risen = true }
    val rise by app.animix.ui.theme.animateMotionFloatAsState(if (risen) 1f else 0f, androidx.compose.animation.core.tween(AniMixMotion.Page * 2))
    Row(Modifier.fillMaxWidth().height(72.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
        minutes.forEachIndexed { index, value ->
            Box(Modifier.weight(1f).fillMaxHeight((value.toFloat() / max * rise).coerceAtLeast(0.04f))
                .clip(AniMixTheme.shapes.small).background(when {
                    index == minutes.lastIndex && value > 0 -> colors.accent
                    value > 0 -> colors.accent.copy(alpha = 0.35f)
                    else -> colors.outline
                }))
        }
    }
    Row(Modifier.padding(top = 8.dp)) {
        Txt("13 дней назад", AniMixTheme.type.micro, modifier = Modifier.weight(1f))
        Txt(if ((minutes.lastOrNull() ?: 0) > 0) "Сегодня · ${minutes.last()} мин" else "Сегодня", AniMixTheme.type.micro)
    }
}

@Composable
internal fun GenreTaste(genres: List<Pair<String, Int>>) {
    val max = genres.maxOf { it.second }.coerceAtLeast(1)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        genres.forEach { (name, weight) ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Txt(name, AniMixTheme.type.caption, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(20.dp))
                ProgressLine(weight.toFloat() / max, Modifier.width(112.dp))
            }
        }
    }
}

internal fun profileHours(minutes: Int): String = when {
    minutes == 0 -> "0"
    minutes < 600 -> "${minutes / 60},${minutes % 60 * 10 / 60}"
    else -> "${minutes / 60}"
}

internal fun profileDaysWord(n: Int): String = when {
    n % 100 in 11..14 -> "дней"
    n % 10 == 1 -> "день"
    n % 10 in 2..4 -> "дня"
    else -> "дней"
}


