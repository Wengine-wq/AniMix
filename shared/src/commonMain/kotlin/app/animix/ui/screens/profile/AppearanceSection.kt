package app.animix.ui.screens.profile

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.animix.AppGraph
import app.animix.core.AppIcon
import app.animix.core.ThemeMode
import app.animix.ui.components.*
import app.animix.ui.icons.AniMixIcons
import app.animix.ui.theme.AniMixColors
import app.animix.ui.theme.AniMixTheme
import app.animix.ui.theme.WinterDark
import app.animix.ui.theme.WinterLight
import app.animix.ui.theme.WinterSnow
import app.animix.ui.theme.at
import app.animix.ui.theme.activeWinterTheme
import app.animix.ui.theme.rememberWinterSeason
import app.animix.ui.theme.themeColors

/**
 * «Внешний вид»: theme previews, separate launcher icons, the winter reward and animations.
 */
@Composable
internal fun AppearanceSection(graph: AppGraph) {
    val settings by graph.settings.state.collectAsState()
    val level by graph.level.collectAsState()
    val library by graph.library.state.collectAsState()
    val winterSeason = rememberWinterSeason()
    val winterActive = activeWinterTheme(settings.winterThemeYear, winterSeason, library.reviewedYears)
    val permanentTheme = settings.themeMode.at(level.level)
    val currentIcon = settings.appIcon.at(level.level)
    val haptics = rememberHaptics()
    val colors = AniMixTheme.colors
    Txt("Тема", AniMixTheme.type.heading)
    val name = if (winterActive) "Зимняя тема" else permanentTheme.label
    val preview = when {
        winterActive -> if (colors.isDark) WinterDark else WinterLight
        else -> themeColors(permanentTheme, colors.isDark)
    }
    val previewIcon = when (permanentTheme) {
        ThemeMode.Ice -> AppIcon.Ice
        ThemeMode.Coal -> AppIcon.Coal
        ThemeMode.Dawn -> AppIcon.Dawn
        else -> AppIcon.Classic
    }
    Spacer(Modifier.height(12.dp))
    Box(Modifier.fillMaxWidth().clip(AniMixTheme.shapes.large).background(preview.surfaceRaised)) {
        if (winterActive) WinterSnow(Modifier.matchParentSize(), preview, animated = false)
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Image(appIconPainter(previewIcon), null, Modifier.size(58.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Txt(name, AniMixTheme.type.subheading, color = preview.textPrimary)
                Txt("Текущая тема", AniMixTheme.type.caption, color = preview.accentText)
                Txt(when {
                    winterActive -> "Ледяное стекло и снежная пыль"
                    permanentTheme == ThemeMode.System -> "Подстраивается под светлый или тёмный режим устройства"
                    permanentTheme == ThemeMode.Dusk -> "Черничный фон и лавандовый акцент"
                    permanentTheme == ThemeMode.Dawn -> "Ледниковый голубой и белый"
                    permanentTheme == ThemeMode.Ice -> "Персиковая пастель и пудровая сирень"
                    else -> "Ночное небо и акцент Arctic Blue"
                }, AniMixTheme.type.caption, color = preview.textSecondary)
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    OptionGrid(ThemeMode.entries) { mode, modifier ->
        val open = level.level >= mode.unlockLevel
        ThemeCard(mode, !winterActive && permanentTheme == mode, open, modifier) {
            if (permanentTheme != mode || winterActive) {
                haptics.tick()
                graph.settings.update { it.copy(themeMode = mode, winterThemeYear = null) }
                graph.achievements.themeChosen(mode.name)
            }
        }
    }
    Txt(themeNote(settings.themeMode, level.level), AniMixTheme.type.micro, modifier = Modifier.padding(start = 4.dp, top = 10.dp))

    if (winterSeason != null) {
        val open = winterSeason in library.reviewedYears
        Spacer(Modifier.height(18.dp))
        OptionSurface(winterActive, open, Modifier.fillMaxWidth(), "Зимняя тема", onClick = {
            haptics.toggle(!winterActive)
            graph.settings.update { it.copy(winterThemeYear = if (winterActive) null else winterSeason) }
        }) {
            Row(Modifier.fillMaxWidth().height(72.dp).clip(AniMixTheme.shapes.small)) {
                PaletteSwatch(WinterDark, Modifier.weight(1f).fillMaxHeight(), winter = true)
                PaletteSwatch(WinterLight, Modifier.weight(1f).fillMaxHeight(), winter = true)
            }
            Spacer(Modifier.height(8.dp))
            Txt("Зимняя тема", AniMixTheme.type.subheading)
            Txt(if (open) "До конца февраля. Затем вернётся «${permanentTheme.label}»."
                else "Откроется после просмотра итогов $winterSeason года",
                AniMixTheme.type.caption, align = TextAlign.Center)
            if (open) {
                Spacer(Modifier.height(8.dp))
                Txt(if (winterActive) "Вернуться к постоянной теме" else "Включить зимнюю тему", AniMixTheme.type.label,
                    color = colors.accentText, align = TextAlign.Center,
                    modifier = Modifier.background(colors.accentSoft, AniMixTheme.shapes.pill).padding(horizontal = 12.dp, vertical = 7.dp))
            }
        }
    }

    Spacer(Modifier.height(28.dp))
    Txt("Значок приложения", AniMixTheme.type.heading)
    Spacer(Modifier.height(12.dp))
    OptionGrid(AppIcon.entries, columns = 4) { icon, modifier ->
        IconCard(icon, currentIcon == icon, level.level >= icon.unlockLevel, modifier) {
            if (currentIcon != icon) haptics.tick()
            graph.settings.update { it.copy(appIcon = icon) }
        }
    }
    Txt(if (app.animix.core.Platform.name == "Android") "Значок на рабочем столе сменится, когда вы выйдете из AniMix; лаунчеру может понадобиться несколько секунд."
        else "Значок окна и панели задач меняется сразу.", AniMixTheme.type.micro, modifier = Modifier.padding(start = 4.dp, top = 10.dp))

    Spacer(Modifier.height(28.dp))
    Panel(outlined = false) {
        ToggleRow("Анимации и переходы", settings.animationsAllowed,
            { value -> graph.settings.update { it.copy(animationsEnabled = value) } }, AniMixIcons.Play,
            subtitle = if (settings.batterySaver) "Отключены режимом экономии батареи" else "Плавные переходы, нажатия и индикаторы",
            enabled = !settings.batterySaver)
    }
}

private fun themeNote(mode: ThemeMode, level: Int): String = when {
    level < mode.unlockLevel -> "${mode.label} откроется на ${mode.unlockLevel}-м уровне. Пока действует тема системы."
    else -> "Значок приложения можно выбрать отдельно."
}

/** Three cards in a row on a phone, all five in one row on a wide screen. */
@Composable
private fun <T> OptionGrid(items: List<T>, columns: Int? = null, card: @Composable (T, Modifier) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale
        val fitting = (maxWidth.value / (88f * fontScale)).toInt().coerceAtLeast(2)
        val perRow = minOf(columns ?: if (maxWidth >= 560.dp) items.size else 3, fitting)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items.chunked(perRow).forEach { row ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { card(it, Modifier.weight(1f).fillMaxHeight()) }
                    repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun OptionSurface(chosen: Boolean, open: Boolean, modifier: Modifier, description: String, onClick: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val colors = AniMixTheme.colors
    val interaction = remember { MutableInteractionSource() }
    val shape = AniMixTheme.shapes.medium
    Column(
        modifier.pressScale(interaction).clip(shape)
            .background(if (chosen) colors.accentSoft else colors.surface)
            .clickable(interaction, indication = androidx.compose.foundation.LocalIndication.current, enabled = open, role = Role.RadioButton, onClickLabel = description, onClick = onClick)
            .semantics { selected = chosen }
            .focusOutline(interaction, shape).padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content,
    )
}

@Composable
private fun ThemeCard(mode: ThemeMode, selected: Boolean, open: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = AniMixTheme.colors
    OptionSurface(selected, open, modifier, mode.label, onClick) {
        Box(Modifier.fillMaxWidth().height(58.dp).clip(AniMixTheme.shapes.small)) {
            if (mode == ThemeMode.System) Row(Modifier.fillMaxSize()) {
                PaletteSwatch(themeColors(ThemeMode.System, true), Modifier.weight(1f).fillMaxHeight())
                PaletteSwatch(themeColors(ThemeMode.System, false), Modifier.weight(1f).fillMaxHeight())
            } else PaletteSwatch(themeColors(mode, true), Modifier.fillMaxSize())
            if (selected) {
                Box(Modifier.align(Alignment.TopEnd).padding(4.dp).size(19.dp).background(colors.accent, CircleShape),
                    contentAlignment = Alignment.Center) {
                    Icon(AniMixIcons.Check, "Выбрана", Modifier.size(13.dp), tint = colors.onSolidAccent)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Txt(mode.label.removePrefix("Horizon "), AniMixTheme.type.label, color = if (selected) colors.textPrimary else colors.textSecondary,
            maxLines = 2, align = TextAlign.Center)
        if (!open) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
            Icon(AniMixIcons.Lock, null, Modifier.size(11.dp), tint = colors.textMuted)
            Spacer(Modifier.width(3.dp))
            Txt("${mode.unlockLevel} ур.", AniMixTheme.type.micro, maxLines = 1)
        }
    }
}

/** A tiny screen in the palette: its background, a card and the accent. */
@Composable
private fun PaletteSwatch(palette: AniMixColors, modifier: Modifier, winter: Boolean = false) {
    Box(modifier.background(palette.background)) {
        if (winter) WinterSnow(Modifier.matchParentSize(), palette, animated = false)
        Box(Modifier.matchParentSize().padding(6.dp).clip(AniMixTheme.shapes.small)) {
            Box(Modifier.fillMaxWidth(.80f).fillMaxHeight(.82f).align(Alignment.TopStart)
                .background(palette.surface, AniMixTheme.shapes.small))
            Column(Modifier.align(Alignment.TopStart).padding(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.width(23.dp).height(5.dp).background(palette.textPrimary.copy(alpha = 0.8f), AniMixTheme.shapes.pill))
                Box(Modifier.width(14.dp).height(3.dp).background(palette.textSecondary.copy(alpha = 0.6f), AniMixTheme.shapes.pill))
            }
            Box(Modifier.align(Alignment.BottomEnd).fillMaxWidth(.66f).height(13.dp).clip(AniMixTheme.shapes.pill).background(palette.accentGradient))
        }
    }
}

@Composable
private fun IconCard(icon: AppIcon, selected: Boolean, open: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = AniMixTheme.colors
    OptionSurface(selected, open, modifier, "Значок «${icon.label}»", onClick) {
        Box(contentAlignment = Alignment.Center) {
            Image(appIconPainter(icon), null, Modifier.size(52.dp).alpha(if (open) 1f else 0.72f))
            if (!open || selected) Box(Modifier.align(Alignment.BottomEnd).size(19.dp)
                .background(if (selected) colors.accentStrong else colors.surfaceRaised, CircleShape), contentAlignment = Alignment.Center) {
                Icon(if (selected) AniMixIcons.Check else AniMixIcons.Lock, if (selected) "Выбран" else null,
                    Modifier.size(12.dp), tint = if (selected) colors.onSolidAccent else colors.textSecondary)
            }
        }
        Spacer(Modifier.height(6.dp))
        Txt(icon.label, AniMixTheme.type.label, color = if (selected) colors.textPrimary else colors.textSecondary,
            maxLines = 2, align = TextAlign.Center)
        if (!open) Txt("${icon.unlockLevel} ур.", AniMixTheme.type.micro)
    }
}
