package app.animix.ui.screens.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.animix.AppGraph
import app.animix.core.ThemeMode
import app.animix.core.CatalogSource
import app.animix.data.AppRelease
import app.animix.data.DownloadSlots
import app.animix.ui.components.*
import app.animix.ui.icons.AniMixIcons
import app.animix.ui.navigation.Navigator
import app.animix.ui.navigation.Route
import app.animix.ui.theme.AniMixTheme
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Settings are grouped into categories; each opens its own page. */
private enum class SettingsCategory(val title: String, val icon: ImageVector) {
    Account("Аккаунт", AniMixIcons.User),
    Devices("Устройства", AniMixIcons.Link),
    Appearance("Внешний вид", AniMixIcons.Palette),
    Playback("Воспроизведение", AniMixIcons.Play),
    Notifications("Уведомления", AniMixIcons.Bell),
    Lists("Списки", AniMixIcons.Bookmark),
    Downloads("Загрузки", AniMixIcons.Download),
    Catalog("Источник каталога", AniMixIcons.Compass),
    Import("Импорт списков", AniMixIcons.Share),
    Network("Соединение", AniMixIcons.Wifi),
    Performance("Производительность", AniMixIcons.Battery),
    Data("Данные и кэш", AniMixIcons.Refresh),
    About("О приложении", AniMixIcons.Info),
}

@Composable
fun SettingsScreen(graph: AppGraph, navigator: Navigator, contentPadding: PaddingValues) {
    val settings by graph.settings.state.collectAsState()
    val link by graph.link.state.collectAsState()
    ScreenColumn(contentPadding) {
        PageHeader("Настройки", { navigator.back() }, Modifier.padding(top = 12.dp))
        Spacer(Modifier.height(24.dp))
        // An update put off with «Позже» waits here until the next launch shows it again.
        val updates by graph.updates.state.collectAsState()
        if (updates.available != null) {
            Panel(outlined = false) {
                Column(Modifier.padding(16.dp)) {
                    app.animix.ui.screens.home.UpdateDetails(graph)
                    Spacer(Modifier.height(14.dp))
                    PrimaryButton("Обновить", graph.updates::install, Modifier.fillMaxWidth(), icon = AniMixIcons.Download, enabled = !updates.downloading)
                }
            }
            Spacer(Modifier.height(24.dp))
        }
        // History and achievements live in the profile menu. About also exposes the project links.
        // Four named groups instead of one long list: what it is about reads before the rows.
        val groups = listOf(
            "Профиль" to listOf(SettingsCategory.Account, SettingsCategory.Devices),
            "Просмотр" to listOf(SettingsCategory.Appearance, SettingsCategory.Playback, SettingsCategory.Notifications),
            "Коллекция" to listOf(SettingsCategory.Catalog, SettingsCategory.Lists, SettingsCategory.Downloads, SettingsCategory.Import),
            "Устройство" to listOf(SettingsCategory.Network, SettingsCategory.Performance, SettingsCategory.Data, SettingsCategory.About),
        )
        groups.forEachIndexed { groupIndex, (groupTitle, shown) ->
          if (groupIndex > 0) Spacer(Modifier.height(24.dp))
          RowGroup(groupTitle, outlined = false) {
            shown.forEachIndexed { index, category ->
                val summary = when (category) {
                    SettingsCategory.Appearance -> settings.themeMode.label
                    SettingsCategory.Playback -> if (settings.autoNextEpisode) "Автопереход вкл." else "Автопереход выкл."
                    SettingsCategory.Lists -> if (settings.favoritesLast) "Избранное в конце" else "Избранное первым"
                    SettingsCategory.Downloads -> settings.downloadQuality ?: "Не выбрано"
                    SettingsCategory.Catalog -> settings.catalogSource.label
                    SettingsCategory.Import -> "Shikimori, Anixart, 2.x"
                    SettingsCategory.Network -> if (settings.smartConnection) "Умное" else "Обычное"
                    SettingsCategory.Performance -> settings.playerMode.label + if (settings.batterySaver) " · экономия" else ""
                    SettingsCategory.Notifications -> if (settings.notifyNewEpisodes) "Новые серии" else "Выключены"
                    SettingsCategory.Data -> "Объём и очистка"
                    SettingsCategory.Account -> "Локальный профиль"
                    SettingsCategory.Devices -> when (link.peers.size) { 0 -> "Horizon Link"; 1 -> link.peers.first().name; else -> "Связано: ${link.peers.size}" }
                    SettingsCategory.About -> AppRelease.version
                }
                NavRow(category.title, category.icon, onClick = { navigator.push(Route.SettingsSection(category.name)) }, trailing = summary)
                if (index < shown.lastIndex) Divider()
            }
          }
        }
        Spacer(Modifier.height(12.dp))
        Spacer(Modifier.height(24.dp))
        Txt(AppRelease.label, AniMixTheme.type.caption, modifier = Modifier.align(Alignment.CenterHorizontally), align = TextAlign.Center)
    }
}

@Composable
fun SettingsSectionScreen(graph: AppGraph, navigator: Navigator, contentPadding: PaddingValues, id: String) {
    val settings by graph.settings.state.collectAsState()
    val scope = rememberCoroutineScope()
    val category = SettingsCategory.entries.firstOrNull { it.name == id } ?: SettingsCategory.Appearance
    ScreenColumn(contentPadding) {
        PageHeader(category.title, { navigator.back() }, Modifier.padding(top = 12.dp))
        Spacer(Modifier.height(24.dp))
        when (category) {
            SettingsCategory.Appearance -> AppearanceSection(graph)
            SettingsCategory.Catalog -> CatalogSourceOptions(graph, settings.catalogSource)
            SettingsCategory.Performance -> {
                // The player is chosen like the theme: two named options side by side, the chosen one explained below.
                Txt("Вид плеера", AniMixTheme.type.heading)
                Spacer(Modifier.height(12.dp))
                Panel(outlined = false) {
                    Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        app.animix.core.PlayerMode.entries.forEach { mode ->
                            ThemeOption(mode.label, if (mode == app.animix.core.PlayerMode.Plus) AniMixIcons.Sparkle else AniMixIcons.Play,
                                settings.playerMode == mode, Modifier.weight(1f)) { graph.settings.update { it.copy(playerMode = mode) } }
                        }
                    }
                    Txt(when (settings.playerMode) {
                        app.animix.core.PlayerMode.Plus -> "Стекло, свечение рамок и «картинка в картинке»."
                        app.animix.core.PlayerMode.Simple -> "Без стекла и свечения — легче для слабых устройств."
                    }, AniMixTheme.type.caption, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp))
                }
                Spacer(Modifier.height(24.dp))
                Panel(outlined = false) {
                    ToggleRow("Жидкое стекло", settings.liquidGlass && !settings.batterySaver,
                        { value -> graph.settings.update { it.copy(liquidGlass = value) } }, AniMixIcons.Sparkle,
                        subtitle = if (settings.batterySaver) "Отключено режимом экономии батареи"
                            else "Блики на стекле и живое движение",
                        enabled = !settings.batterySaver)
                    Divider()
                    // 1.5: the light on glass edges answers to the phone's tilt (the cursor on a PC); off keeps it still.
                    ToggleRow("Живой отблеск", !settings.staticGlint && settings.liquidGlass && !settings.batterySaver,
                        { value -> graph.settings.update { it.copy(staticGlint = !value) } }, AniMixIcons.Sun,
                        subtitle = when {
                            settings.batterySaver -> "Отключено режимом экономии батареи"
                            !settings.liquidGlass -> "Нужно жидкое стекло"
                            !settings.staticGlint -> if (app.animix.core.Platform.name == "Android") "Грани стекла ловят свет, когда вы наклоняете телефон"
                                else "Грани стекла ловят свет вслед за курсором"
                            else -> "Отблеск статичный — свет всегда сверху слева"
                        },
                        enabled = settings.liquidGlass && !settings.batterySaver)
                    Divider()
                    ToggleRow("Экономия батареи", settings.batterySaver,
                        { value -> graph.settings.update { it.copy(batterySaver = value) } }, AniMixIcons.Battery,
                        subtitle = "Без анимаций, размытия и свечения")
                }
            }
            SettingsCategory.Notifications -> {
                val askPermission = app.animix.data.downloads.rememberDownloadPermissionRequest()
                Panel(outlined = false) {
                    ToggleRow("Новые серии", settings.notifyNewEpisodes, { v ->
                        graph.settings.update { it.copy(notifyNewEpisodes = v) }
                        if (v) askPermission()
                    }, AniMixIcons.Bell, subtitle = "Онгоинги из «Смотрю»")
                    Divider()
                    ToggleRow("Серия в моей озвучке", settings.notifyDubbing, { v -> graph.settings.update { it.copy(notifyDubbing = v) } }, AniMixIcons.Mic,
                        subtitle = if (settings.notifyNewEpisodes) "Когда выйдет в выбранной озвучке" else "Сначала включите новые серии",
                        enabled = settings.notifyNewEpisodes)
                }
                Txt(if (app.animix.core.Platform.name == "Android") "Проверка каждые полчаса, в фоне — раз в несколько часов."
                    else "Проверка каждые полчаса, пока AniMix открыт.",
                    AniMixTheme.type.micro, modifier = Modifier.padding(start = 4.dp, top = 10.dp))
            }
            SettingsCategory.Playback -> Panel(outlined = false) {
                ToggleRow("Автопереход к следующей серии", settings.autoNextEpisode, { v -> graph.settings.update { it.copy(autoNextEpisode = v, autoNextAsked = true) }; if (v) graph.achievements.settingEnabled("autoNextEpisode") }, AniMixIcons.Play)
                Divider()
                ToggleRow("Пропускать опенинги", settings.skipOpenings, { v -> graph.settings.update { it.copy(skipOpenings = v) }; if (v) graph.achievements.settingEnabled("skipOpenings") }, AniMixIcons.Clock)
                Divider()
                ToggleRow("Пропускать эндинги", settings.skipEndings, { v -> graph.settings.update { it.copy(skipEndings = v) }; if (v) graph.achievements.settingEnabled("skipEndings") }, AniMixIcons.Clock)
                Divider()
                ToggleRow("Без рамок", settings.fillScreen, { v -> graph.settings.update { it.copy(fillScreen = v) } }, AniMixIcons.Fill, subtitle = "Кадр на весь плеер")
                Divider()
                ToggleRow("Свечение рамок", settings.ambientGlow, { v -> graph.settings.update { it.copy(ambientGlow = v) } }, AniMixIcons.Sun,
                    subtitle = if (settings.batterySaver) "Отключено режимом экономии батареи" else "Поля вокруг кадра в его цветах",
                    enabled = !settings.batterySaver)
            }
            SettingsCategory.Lists -> Panel(outlined = false) {
                ToggleRow("Избранное в конце списков", settings.favoritesLast, { v -> graph.settings.update { it.copy(favoritesLast = v) } }, AniMixIcons.Heart, subtitle = "Обычно оно первое")
            }
            SettingsCategory.Downloads -> {
                val activeSlots by graph.downloadSlots.collectAsState()
                Txt("Одновременно скачиваемые серии", AniMixTheme.type.heading)
                Txt("Сейчас доступно $activeSlots", AniMixTheme.type.caption, Modifier.padding(top = 5.dp, bottom = 16.dp))
                DownloadSlotOptions("Wi-Fi и проводная сеть", AniMixIcons.Wifi, settings.wifiDownloadSlots) { count ->
                    graph.settings.update { it.copy(wifiDownloadSlots = count) }
                }
                if (app.animix.core.Platform.name == "Android") {
                    Spacer(Modifier.height(16.dp))
                    DownloadSlotOptions("Мобильная сеть", AniMixIcons.Phone, settings.mobileDownloadSlots) { count ->
                        graph.settings.update { it.copy(mobileDownloadSlots = count) }
                    }
                    Txt(
                        "Экономия трафика ограничивает загрузки в лимитной сети до одной серии.",
                        AniMixTheme.type.caption, Modifier.padding(top = 12.dp),
                    )
                }
                Spacer(Modifier.height(28.dp))
                Txt("Качество загрузки", AniMixTheme.type.heading, Modifier.padding(bottom = 10.dp))
                app.animix.ui.screens.downloads.DownloadQualityOptions(settings.downloadQuality) { quality ->
                    graph.settings.update { it.copy(downloadQuality = quality) }
                }
                Txt(if (settings.downloadQuality == null) "Спросим при первой загрузке" else "Если качества нет, выберем ближайшее ниже",
                    AniMixTheme.type.caption, modifier = Modifier.padding(top = 10.dp))
            }
            SettingsCategory.Network -> {
                Panel(outlined = false) {
                    ToggleRow(
                        "Умное соединение", settings.smartConnection, { v -> graph.settings.update { it.copy(smartConnection = v) } }, AniMixIcons.Wifi,
                        subtitle = "Следующая серия готова заранее",
                    )
                    Divider()
                    ToggleRow(
                        "Экономия трафика", settings.trafficSaver, { v -> graph.settings.update { it.copy(trafficSaver = v) } }, AniMixIcons.Download,
                        subtitle = "В мобильной сети до 720p",
                    )
                }
                Spacer(Modifier.height(10.dp))
                Txt(
                    if (app.animix.data.isNetworkMetered()) "Сейчас: мобильная или лимитная сеть" else "Сейчас: безлимитная сеть",
                    AniMixTheme.type.micro,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
            SettingsCategory.Import -> ImportSection(graph, navigator)
            SettingsCategory.About -> AboutSection(graph)
            SettingsCategory.Data -> StorageSection(graph, navigator)
            SettingsCategory.Account -> AccountSection(graph, navigator)
            SettingsCategory.Devices -> DevicesSection(graph, navigator)
        }
    }
}

@Composable
private fun CatalogSourceOptions(graph: AppGraph, selected: CatalogSource) {
    val colors = AniMixTheme.colors
    val haptics = rememberHaptics()
    var check by remember(selected) { mutableIntStateOf(0) }
    val result = if (check == 0) null else rememberLoad(selected to check) {
        withTimeoutOrNull(20_000) {
            graph.anime.checkCatalog(selected)
        }
    }.value
    Txt("Источник определяет подборки, поиск и описания. Видео и скачанные серии открываются из своих источников.",
        AniMixTheme.type.body, Modifier.padding(bottom = 20.dp))
    Column(Modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        CatalogSource.entries.forEach { source ->
            val chosen = source == selected
            val shikimori = source == CatalogSource.Shikimori
            val interaction = remember { MutableInteractionSource() }
            val shape = AniMixTheme.shapes.extraLarge
            Row(
                Modifier.fillMaxWidth().heightIn(min = 88.dp).pressScale(interaction).clip(shape)
                    .background(if (chosen) colors.accentSoft else androidx.compose.ui.graphics.Color.Transparent)
                    .selectable(chosen, interactionSource = interaction, indication = androidx.compose.foundation.LocalIndication.current,
                        role = Role.RadioButton, onClick = {
                            if (!chosen) {
                                haptics.tick()
                                graph.settings.update { it.copy(catalogSource = source) }
                            }
                        })
                    .focusOutline(interaction, shape)
                    .padding(horizontal = 16.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(Modifier.size(if (chosen) 48.dp else 42.dp)
                    .background(if (chosen) colors.accentStrong else colors.actionSurface, AniMixTheme.shapes.large),
                    contentAlignment = Alignment.Center) {
                    Icon(if (shikimori) AniMixIcons.Layers else AniMixIcons.Compass, null, Modifier.size(21.dp),
                        tint = if (chosen) colors.onSolidAccent else colors.textSecondary)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (chosen) Txt("Текущий источник", AniMixTheme.type.micro, color = colors.accentText)
                    Txt(source.label, if (chosen) AniMixTheme.type.heading else AniMixTheme.type.subheading)
                    Txt(if (shikimori) "Русскоязычный каталог. Сервер может отвечать нестабильно."
                        else "Основной каталог с русскими названиями и описаниями.", AniMixTheme.type.caption)
                }
                if (chosen) Icon(AniMixIcons.Check, null, Modifier.size(20.dp), tint = colors.accentText)
            }
        }
    }
    Spacer(Modifier.height(28.dp))
    Txt("Доступность каталога", AniMixTheme.type.heading, Modifier.padding(bottom = 10.dp))
    Column(Modifier.fillMaxWidth().padding(horizontal = 2.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val failed = result is Load.Failed || result is Load.Ready && result.value != true
            Txt(when (result) {
                null -> "${selected.label} · не проверялся"
                Load.Loading -> "Проверяем ${selected.label}…"
                is Load.Failed -> "Каталог сейчас недоступен"
                is Load.Ready -> when (result.value) {
                    true -> "${selected.label} отвечает"
                    false -> "Каталог ответил без результатов"
                    null -> "Сервер долго не отвечает"
                }
            }, AniMixTheme.type.bodyStrong, color = if (failed) colors.danger else colors.textPrimary)
            if (result is Load.Failed) Txt(result.error.userMessage(), AniMixTheme.type.caption)
            if (failed && selected == CatalogSource.Shikimori) {
                Txt("При сбое главная, поиск и карточки могут не загрузиться. MyAnimeList можно выбрать выше.", AniMixTheme.type.caption)
            }
            SecondaryButton(if (failed) "Повторить проверку" else "Проверить доступность", { check++ },
                icon = AniMixIcons.Refresh, enabled = result !is Load.Loading)
    }
}

@Composable
private fun DownloadSlotOptions(label: String, icon: ImageVector, count: Int, onSelect: (Int) -> Unit) {
    val colors = AniMixTheme.colors
    val shape = AniMixTheme.shapes.pill
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icon, null, Modifier.size(19.dp), tint = colors.accentText)
        Txt(label, AniMixTheme.type.subheading)
    }
    Row(Modifier.fillMaxWidth().padding(top = 7.dp).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (limit in DownloadSlots) {
            val selected = count.coerceIn(DownloadSlots) == limit
            Box(Modifier.weight(1f).heightIn(min = 48.dp).clip(shape)
                .background(if (selected) colors.accentSoft else colors.chip)
                .selectable(selected, role = Role.RadioButton, onClick = { onSelect(limit) }),
                contentAlignment = Alignment.Center) {
                Txt(limit.toString(), AniMixTheme.type.subheading,
                    color = if (selected) colors.accentText else colors.textSecondary)
            }
        }
    }
}

@Composable
internal fun ScreenColumn(contentPadding: PaddingValues, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    val scroll = rememberScrollState()
    val bar = remember { PageBarState() }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val pageHaze = rememberPageHaze()
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        CompositionLocalProvider(LocalPageBar provides bar) {
            Box(Modifier.fillMaxSize().pageHazeSource(pageHaze), contentAlignment = Alignment.TopCenter) {
                Column(
                    Modifier.widthIn(max = 720.dp).fillMaxSize().verticalScroll(scroll)
                        .padding(contentPadding).padding(horizontal = 20.dp).padding(bottom = 24.dp),
                    content = content,
                )
            }
        }
        // The page's own header is about 56 dp tall: the bar takes over over the next 32 dp of scroll.
        val title = bar.title
        val back = bar.onBack
        if (title != null && back != null) CollapsedPageBar(title, back,
            shown = { with(density) { (scroll.value - 48.dp.toPx()) / 32.dp.toPx() } },
            topInset = contentPadding.calculateTopPadding(), source = pageHaze)
    }
}

@Composable
private fun Divider() = RowDivider()

@Composable
private fun ThemeOption(label: String, icon: ImageVector, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = AniMixTheme.colors
    Column(
        modifier.clip(AniMixTheme.shapes.medium)
            .background(if (selected) colors.accentSoft else colors.surface)
            .clickable(onClick = onClick).padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = if (selected) colors.accent else colors.textSecondary)
        Spacer(Modifier.height(6.dp))
        Txt(label, AniMixTheme.type.label, color = if (selected) colors.textPrimary else colors.textSecondary)
    }
}
