package app.animix.ui.screens.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.Image
import androidx.compose.ui.semantics.Role
import app.animix.resources.Res
import org.jetbrains.compose.resources.painterResource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import app.animix.ui.components.at
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.compose.foundation.text.BasicText
import app.animix.AppGraph
import app.animix.Ambient
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import app.animix.ui.components.PageIndicator
import app.animix.ui.components.Appear
import app.animix.ui.components.AniMixDialog
import app.animix.ui.components.deliberateHold
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import app.animix.ui.theme.AniMixMotion
import app.animix.ui.theme.LocalUiPerformance
import kotlinx.coroutines.launch
import app.animix.ui.components.accentGlow
import app.animix.ui.components.controlGlass
import app.animix.ui.components.pressScale
import app.animix.ui.components.softShadow
import app.animix.ui.components.rim
import app.animix.data.library.ContinueItem
import app.animix.data.library.continueWatching
import app.animix.data.library.reviewAccess
import app.animix.ui.components.ProgressLine
import app.animix.ui.components.PrimaryButton
import app.animix.ui.components.SecondaryButton
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import app.animix.data.shikimori.CatalogOrder
import app.animix.data.shikimori.CatalogQuery
import app.animix.model.Anime
import app.animix.resources.animix_mark
import app.animix.resources.animix_logo
import app.animix.ui.components.AnimeCard
import app.animix.ui.components.AnimeShelfPlaceholder
import app.animix.ui.components.SkeletonGroup
import app.animix.ui.components.SkeletonText
import app.animix.ui.components.AnimeCardPlaceholder
import app.animix.ui.components.Load
import app.animix.ui.components.MessageState
import app.animix.ui.components.RemoteImage
import app.animix.ui.components.SectionHeader
import app.animix.ui.components.Shimmer
import app.animix.ui.components.Chip
import app.animix.ui.components.Txt
import app.animix.ui.components.formatScore
import app.animix.ui.components.metaLine
import app.animix.ui.components.rememberLoad
import app.animix.ui.components.userMessage
import app.animix.ui.icons.AniMixIcons
import app.animix.ui.components.IconCircle
import app.animix.ui.navigation.Navigator
import app.animix.ui.navigation.Route
import app.animix.ui.theme.AniMixTheme



/** Bullet lines of the first list in GitHub release notes ("- …" or "* …"), without markdown emphasis. */
internal fun releaseChanges(notes: String): List<String> {
    val lines = notes.lines().map { it.trim() }
    val start = lines.indexOfFirst { it.startsWith("- ") || it.startsWith("* ") }.takeIf { it >= 0 } ?: return emptyList()
    return lines.drop(start).takeWhile { it.startsWith("- ") || it.startsWith("* ") }
        .map { it.drop(2).replace("**", "").replace("`", "").trim() }.filter { it.isNotEmpty() }
}

internal fun carouselStartPage(count: Int): Int = if (count <= 1) 0 else (Int.MAX_VALUE / 2).let { it - it % count }
internal fun carouselItem(page: Int, count: Int): Int = if (count <= 1) 0 else ((page % count) + count) % count

@Composable
fun HomeScreen(graph: AppGraph, navigator: Navigator, contentPadding: PaddingValues) {
    val ongoing = rememberLoad(Unit) { force -> graph.anime.ongoing(force) }
    val popular = rememberLoad(Unit) { force -> graph.anime.popular(force) }
    val top = rememberLoad(Unit) { force -> graph.anime.topRated(force) }
    val open: (Anime) -> Unit = { navigator.push(Route.Detail(it)) }
    var heroImage by remember { mutableStateOf<String?>(null) }
    Ambient(heroImage)
    val library by graph.library.state.collectAsState()
    val continueItems = remember(library) { library.continueWatching() }
    val settings by graph.settings.state.collectAsState()
    // «Подобрано для вас»: the one shelf of personal picks, each with its reason; «Все» opens «Подборки».
    val source = settings.catalogSource
    val plan = remember(library.entries, source) { app.animix.data.PersonalPickPlan(library, source) }
    val picksOn = plan.taste.isNotEmpty()
    var preview by remember(plan.key) { mutableStateOf(emptyList<app.animix.data.Pick>()) }
    val personal = rememberLoad(plan.key) { force ->
        if (!picksOn) emptyList() else graph.recommendations.personal(
            graph.library.state.value, forceRefresh = force, selected = source, onPreview = { preview = it },
        )
    }
    // Read before building lazy items: each request updates only its own section.
    val ongoingState = ongoing.value
    val popularState = popular.value
    val topState = top.value
    val picks = ((personal.value as? Load.Ready)?.value ?: preview).filter { it.anime.key !in library.entries }
    val picksState = when {
        picks.isNotEmpty() || personal.value is Load.Ready -> Load.Ready(picks.map { it.anime })
        personal.value is Load.Failed -> personal.value as Load.Failed
        else -> Load.Loading
    }
    val pickReasons = picks.mapNotNull { pick -> pick.reason?.let { pick.anime.key to it } }.toMap()

    // Seen «Итоги года» become the first quick chip; until then they get their own banner under the chips.
    val review = remember(library) { library.reviewAccess(app.animix.data.library.dayToDate(app.animix.core.localDayIndex())) }
    val reviewSeen = review.open && review.year in library.reviewedYears

    // Pull down to load the shelves again; what is on screen stays until the new answer comes.
    val refreshing = ongoing.refreshing || popular.refreshing || top.refreshing || personal.refreshing
    app.animix.ui.components.GlassPullToRefresh(refreshing, onRefresh = { ongoing.refresh(); popular.refresh(); top.refresh(); if (picksOn) personal.refresh() },
        topInset = contentPadding.calculateTopPadding()) {
    LazyColumn(state = rememberLazyListState(), modifier = Modifier.fillMaxSize(), contentPadding = contentPadding) {
        item(key = "header") {
            HomeTopBar()
        }
        item(key = "hero") {
            when (val state = ongoingState) {
                Load.Loading -> HomeHeroPlaceholder()
                is Load.Failed -> MessageState("Не удалось загрузить онгоинги", message = state.error.userMessage(),
                    icon = AniMixIcons.Refresh, actionLabel = "Повторить", onAction = ongoing::refresh)
                is Load.Ready -> if (state.value.isNotEmpty()) {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        HeroCarousel(state.value.take(5), open, onShown = { heroImage = it.posterUrl })
                    }
                } else MessageState("Подборка пока пуста", icon = AniMixIcons.Star)
            }
        }
        item(key = "filters") {
            QuickFilters(onOpen = { query, title -> navigator.push(Route.Catalog(query, title)) },
                review = review.year.takeIf { reviewSeen }, onReview = { navigator.push(Route.YearInReview(review.year)) })
        }
        item(key = "continue") { Appear("continue", 0, ShownShelves) {
            val frames by graph.lastFrames.state.collectAsState()
            ContinueShelf(continueItems, frames, onOpen = { item ->
                val saved = graph.downloads.state.value.firstOrNull { d -> d.anime.key == item.entry.anime.key &&
                    d.episode.number == item.episode && d.status == app.animix.data.downloads.DownloadStatus.Completed }
                navigator.push(if (saved != null) Route.Offline(saved.id) else Route.Watch(item.entry.anime, episode = item.episode))
            }) { navigator.push(Route.History) }
        } }
        val whatsNew = "new-sense-2.0"
        if (settings.dismissedWhatsNew != whatsNew) item(key = whatsNew) {
            WhatsNewCard { graph.settings.update { it.copy(dismissedWhatsNew = whatsNew) } }
        }
        if (!reviewSeen) item(key = "year-review") { Appear("year-review", 1, ShownShelves) {
            YearReviewCard(library, review) { year -> navigator.push(Route.YearInReview(year)) }
        } }
        if (picksOn) item(key = "recommendations") { Appear("recommendations", 3, ShownShelves) {
            LoadingShelf("Подобрано для вас", picksState, open, personal::refresh, onMore = { navigator.push(Route.Collections) }, captions = pickReasons)
        } }
        item(key = "ongoing") { Appear("ongoing", 4, ShownShelves) {
            // The request error is already shown by the hero; don't repeat it on the same screen.
            if (ongoingState !is Load.Failed) LoadingShelf("Сейчас на экранах",
                if (ongoingState is Load.Ready) Load.Ready(ongoingState.value.drop(5)) else ongoingState,
                open, ongoing::refresh) {
                navigator.push(Route.Catalog(CatalogQuery(status = "ongoing"), "Сейчас на экранах"))
            }
        } }
        item(key = "popular") { Appear("popular", 5, ShownShelves) {
            LoadingShelf("Популярное", popularState, open, popular::refresh) {
                navigator.push(Route.Catalog(CatalogQuery(kinds = listOf("tv", "movie")), "Популярное"))
            }
        } }
        item(key = "top") { Appear("top", 6, ShownShelves) {
            LoadingShelf("Лучшее по рейтингу", topState, open, top::refresh) {
                navigator.push(Route.Catalog(CatalogQuery(order = CatalogOrder.Ranked), "Лучшее по рейтингу"))
            }
        } }
        item(key = "bottom") { Spacer(Modifier.height(24.dp)) }
    }
    }
}

@Composable
private fun WhatsNewCard(onDismiss: () -> Unit) {
    val colors = AniMixTheme.colors
    val uri = androidx.compose.ui.platform.LocalUriHandler.current
    var failed by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
        Row(Modifier.widthIn(max = 680.dp).fillMaxWidth()
            .background(colors.surfaceRaised, AniMixTheme.shapes.large).padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f).padding(vertical = 5.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Txt("Что нового в New Sense", AniMixTheme.type.subheading)
                Txt("Новая перемотка и стекло в «Плеере+». Новости AniMix выходят в официальном Telegram-канале.",
                    AniMixTheme.type.caption)
                SecondaryButton("Telegram AniMix", {
                    if (runCatching { uri.openUri(app.animix.data.AppLinks.TELEGRAM) }.isSuccess) onDismiss()
                    else failed = true
                })
                if (failed) Txt("Не удалось открыть Telegram. Попробуйте ещё раз.", AniMixTheme.type.caption)
            }
            IconCircle(AniMixIcons.Close, onDismiss, contentDescription = "Закрыть «Что нового»")
        }
    }
}

@Composable
private fun LoadingShelf(title: String, state: Load<List<Anime>>, onOpen: (Anime) -> Unit,
    onRetry: () -> Unit, captions: Map<String, String> = emptyMap(), onMore: (() -> Unit)? = null) {
    when (state) {
        Load.Loading -> AnimeShelfPlaceholder(title, Modifier.padding(bottom = 32.dp), showMore = onMore != null)
        is Load.Ready -> Shelf(title, state.value, onOpen, captions, onMore)
        is Load.Failed -> Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 32.dp)) {
            SectionHeader(title)
            MessageState("Раздел не загрузился", message = state.error.userMessage(), icon = AniMixIcons.Refresh,
                actionLabel = "Повторить", onAction = onRetry)
        }
    }
}

@Composable
fun AniMixWordmark(modifier: Modifier = Modifier) {
    val colors = AniMixTheme.colors
    BasicText(
        buildAnnotatedString {
            append("Ani")
            withStyle(SpanStyle(brush = Brush.verticalGradient(listOf(colors.accentText, colors.accentStrong)))) {
                append("Mix")
            }
        },
        style = AniMixTheme.type.title.copy(fontSize = 30.sp, lineHeight = 36.sp, letterSpacing = (-0.05).em),
        modifier = modifier,
    )
}

@Composable
fun HomeTopBar() {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Row(Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp).height(48.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(Res.drawable.animix_mark), null, Modifier.size(38.dp))
            AniMixWordmark()
        }
    }
}

@Composable
fun HeroCarousel(
    items: List<Anime>,
    onOpen: (Anime) -> Unit,
    onShown: (Anime) -> Unit = {},
    poster: @Composable (Anime, Modifier) -> Unit = { anime, modifier ->
        RemoteImage(anime.posterUrl, modifier, shape = AniMixTheme.shapes.large)
    },
) {
    if (items.isEmpty()) return
    val pager = rememberPagerState(initialPage = carouselStartPage(items.size)) { if (items.size > 1) Int.MAX_VALUE else 1 }
    val performance = LocalUiPerformance.current
    val scope = rememberCoroutineScope()
    val interaction = remember { MutableInteractionSource() }
    val hoverInteraction = remember { MutableInteractionSource() }
    val dragged by pager.interactionSource.collectIsDraggedAsState()
    val pressed by interaction.collectIsPressedAsState()
    val hovered by hoverInteraction.collectIsHoveredAsState()
    val timer = remember { Animatable(0f) }
    var selectionRevision by remember { mutableStateOf(0) }
    val paused = dragged || pressed || hovered || pager.isScrollInProgress
    LaunchedEffect(pager.currentPage, items) { onShown(items[carouselItem(pager.currentPage, items.size)]) }
    LaunchedEffect(pager.settledPage, paused, selectionRevision, items.size, performance.animations) {
        timer.snapTo(0f)
        if (!performance.animations || paused || items.size < 2) return@LaunchedEffect
        timer.animateTo(1f, tween(6_000, easing = LinearEasing))
        // The scroll has its own job: changes to isScrollInProgress reset the timer, not the scroll.
        scope.launch { pager.animateScrollToPage(pager.currentPage + 1,
            animationSpec = tween(AniMixMotion.Page, easing = FastOutSlowInEasing)) }
    }
    val indicator: @Composable (Modifier) -> Unit = { modifier ->
        PageIndicator(items.size, carouselItem(pager.currentPage, items.size) + pager.currentPageOffsetFraction,
            onSelect = { index ->
                selectionRevision++
                val target = pager.currentPage + index - carouselItem(pager.currentPage, items.size)
                scope.launch { if (performance.animations) pager.animateScrollToPage(target,
                    animationSpec = tween(AniMixMotion.Page, easing = FastOutSlowInEasing)) else pager.scrollToPage(target) }
            }, modifier = modifier,
            autoProgress = timer.value.takeIf { performance.animations && !paused })
    }
    Column(Modifier.widthIn(max = 720.dp).fillMaxWidth().hoverable(hoverInteraction)) {
        SectionHeader("Что посмотреть", Modifier.padding(horizontal = 20.dp))
        Spacer(Modifier.height(16.dp))
        val colors = AniMixTheme.colors
        BoxWithConstraints(Modifier.fillMaxWidth().drawWithCache {
            val halo = Brush.radialGradient(
                listOf(colors.accent.copy(alpha = if (colors.isDark) 0.20f else 0.15f), Color.Transparent),
                center = Offset(size.width / 2f, size.height * 0.55f),
                radius = size.minDimension * 0.64f,
            )
            onDrawBehind { drawRect(halo) }
        }, contentAlignment = Alignment.Center) {
            val deckWidth = maxWidth.coerceAtMost(470.dp)
            val cardWidth = featuredCardWidth(deckWidth)
            val shape = AniMixTheme.shapes.large
            val surface = AniMixTheme.colors.surfaceRaised
            HorizontalPager(
                state = pager,
                modifier = Modifier.width(deckWidth),
                beyondViewportPageCount = 1,
                contentPadding = PaddingValues(vertical = 8.dp),
            ) { page ->
                val distanceToCenter = page - pager.currentPage
                val anime = items[carouselItem(page, items.size)]
                val sideInteraction = remember { MutableInteractionSource() }
                val isFront = distanceToCenter == 0
                val cardInteraction = if (isFront) interaction else sideInteraction
                Box(Modifier.fillMaxWidth().zIndex(-kotlin.math.abs(distanceToCenter).toFloat()), contentAlignment = Alignment.Center) {
                    // Snap positions still use full pages. Only the rendered cards are gathered into a deck.
                    if (kotlin.math.abs(distanceToCenter) <= 1 && (items.size != 2 || distanceToCenter >= 0)) {
                        Box(Modifier.width(cardWidth).aspectRatio(0.7f).graphicsLayer {
                            val offset = distanceToCenter - pager.currentPageOffsetFraction
                            val fan = offset.coerceIn(-1f, 1f)
                            val distance = kotlin.math.abs(fan)
                            translationX = -offset * (deckWidth - cardWidth * 0.22f).toPx()
                            translationY = 7.dp.toPx() * distance
                            rotationZ = fan * 6f
                            scaleX = 1f - 0.13f * distance
                            scaleY = scaleX
                            alpha = 1f - 0.24f * distance
                        }.pressScale(cardInteraction).softShadow(shape).clip(shape).background(surface)
                            .clickable(cardInteraction, androidx.compose.foundation.LocalIndication.current,
                                onClickLabel = if (isFront) "Открыть ${anime.title}" else "Выбрать ${anime.title}", role = Role.Button) {
                                if (page == pager.currentPage) onOpen(anime) else scope.launch {
                                    if (performance.animations) pager.animateScrollToPage(page) else pager.scrollToPage(page)
                                }
                            }) {
                            poster(anime, Modifier.fillMaxSize())
                        }
                    }
                }
            }
        }
        FeaturedCaption(items[carouselItem(pager.currentPage, items.size)], Modifier.align(Alignment.CenterHorizontally))
        indicator(Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun FeaturedGeometry(content: @Composable (androidx.compose.ui.unit.Dp) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { content(featuredCardWidth(maxWidth)) }
}

private fun featuredCardWidth(width: androidx.compose.ui.unit.Dp) =
    (width.coerceAtMost(470.dp) * 0.59f).coerceAtMost(270.dp)

@Composable
private fun FeaturedCaption(anime: Anime, modifier: Modifier = Modifier) {
    val colors = AniMixTheme.colors
    Column(modifier.widthIn(max = 420.dp).fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Txt(anime.title, AniMixTheme.type.heading, maxLines = 2, align = androidx.compose.ui.text.style.TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            val meta = anime.metaLine()
            if (meta.isNotBlank()) Txt(meta, AniMixTheme.type.caption, color = colors.textSecondary, maxLines = 1)
            anime.score?.let { score ->
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(AniMixIcons.Star, "Рейтинг", Modifier.size(12.dp), tint = colors.accent)
                    Txt(formatScore(score), AniMixTheme.type.label, color = colors.accentText, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun QuickFilters(onOpen: (CatalogQuery, String) -> Unit, review: Int? = null, onReview: () -> Unit = {}) {
    val presets = listOf(
        Triple("Онгоинги", CatalogQuery(status = "ongoing"), AniMixIcons.Clock),
        Triple("Новинки", CatalogQuery(order = CatalogOrder.AiredOn, status = "released"), AniMixIcons.Star),
        Triple("Фильмы", CatalogQuery(kinds = listOf("movie")), AniMixIcons.Play),
        Triple("Анонсы", CatalogQuery(status = "anons"), AniMixIcons.Bell),
    )
    LazyRow(
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 28.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Already seen: the year stays one tap away, first in the row and in the accent, without a banner.
        if (review != null) item(key = "review") { Chip("Итоги $review", selected = true, onClick = onReview, icon = AniMixIcons.Star) }
        items(presets) { (label, query, icon) ->
            Chip(label, selected = false, onClick = { onOpen(query, label) }, icon = icon)
        }
    }
}

/**
 * «Продолжить просмотр»: wide picture cards, the first thing after the chips. The poster fills the card
 * under a scrim; over it the episode, the title and how far the title is watched; the play button is
 * the accent. A tap opens the episode (a downloaded one plays offline).
 */
@Composable
private fun ContinueShelf(items: List<ContinueItem>, frames: Map<String, okio.Path>, onOpen: (ContinueItem) -> Unit, onMore: () -> Unit) {
    if (items.isEmpty()) return
    val colors = AniMixTheme.colors
    Column(Modifier.padding(bottom = 32.dp)) {
        SectionHeader("Продолжить просмотр", Modifier.padding(horizontal = 20.dp), action = "История", onAction = onMore)
        Spacer(Modifier.height(12.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(items, key = { it.entry.anime.key }) { item ->
                val interaction = remember { MutableInteractionSource() }
                // A hold opens the same menu as a held poster, lit as this very card (its last frame).
                val menu = app.animix.ui.components.LocalPosterMenu.current.takeIf { app.animix.ui.components.LocalPosterActions.current != null }
                val haptics = app.animix.ui.components.rememberHaptics()
                var card by remember { androidx.compose.runtime.mutableStateOf<androidx.compose.ui.layout.LayoutCoordinates?>(null) }
                var held by remember { androidx.compose.runtime.mutableStateOf(false) }
                val frame = frames[item.entry.anime.key]
                val openMenu = {
                    val place = card?.takeIf { it.isAttached }
                    if (menu != null && place != null) menu.request = app.animix.ui.components.PosterMenuRequest(item.entry.anime,
                        place.boundsInRoot(), local = frame)
                }
                Box(
                    Modifier.width(264.dp).aspectRatio(16f / 10f).pressScale(interaction)
                        .onGloballyPositioned { card = it }
                        .then(if (menu != null) Modifier.deliberateHold { haptics.longPress(); held = true; openMenu() } else Modifier)
                        .clip(AniMixTheme.shapes.large)
                        .clickable(interaction, indication = androidx.compose.foundation.LocalIndication.current,
                            role = androidx.compose.ui.semantics.Role.Button) { if (held) held = false else onOpen(item) }
                        .semantics { if (menu != null) onLongClick("Действия с тайтлом") { openMenu(); true } },
                ) {
                    // The moment one stopped at; a title not yet played on this device shows its poster.
                    RemoteImage(item.entry.anime.posterUrl, Modifier.fillMaxSize(), shape = AniMixTheme.shapes.large, local = frame)
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0x14000000), 0.45f to Color(0x33000000), 1f to Color(0xD9000000))))
                    Box(Modifier.align(Alignment.TopEnd).padding(10.dp).size(40.dp)
                        .controlGlass(CircleShape, Color(0xA223293D)), contentAlignment = Alignment.Center) {
                        Icon(AniMixIcons.Play, "Продолжить", Modifier.size(16.dp), tint = Color.White)
                    }
                    Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 14.dp)) {
                        Txt(if (item.episodeStarted) "Серия ${item.episode} · продолжить" else "Серия ${item.episode} · дальше по списку",
                            AniMixTheme.type.micro, color = Color(0xD9FFFFFF), maxLines = 1)
                        Spacer(Modifier.height(2.dp))
                        Txt(item.entry.anime.title, AniMixTheme.type.subheading, color = Color.White, maxLines = 2)
                        Spacer(Modifier.height(10.dp))
                        // Back from the player, the line grows to the new progress instead of jumping.
                        val progress by app.animix.ui.theme.animateMotionFloatAsState(item.titleProgress.coerceAtLeast(0.03f),
                            tween(600, easing = FastOutSlowInEasing))
                        Box(Modifier.fillMaxWidth().height(3.dp).clip(AniMixTheme.shapes.pill).background(Color(0x4DFFFFFF))) {
                            Box(Modifier.fillMaxWidth(progress).fillMaxHeight().background(colors.accent))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Shelf(title: String, items: List<Anime>, onOpen: (Anime) -> Unit, captions: Map<String, String> = emptyMap(), onMore: (() -> Unit)?) {
    if (items.isEmpty()) return
    Column(Modifier.padding(bottom = 32.dp)) {
        SectionHeader(title, Modifier.padding(horizontal = 20.dp), action = if (onMore != null) "Все" else null, onAction = onMore)
        Spacer(Modifier.height(12.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(items, key = { it.key }) { anime ->
                AnimeCard(anime, onClick = { onOpen(anime) }, modifier = Modifier.width(132.dp), caption = captions[anime.key])
            }
        }
    }
}

/** Home shelves already shown in this run of the app: they cascade in once, not on every return to the tab. */
private val ShownShelves = mutableSetOf<String>()

/** Preserves the showcase's proportions while posters load. */
@Composable
internal fun HomeHeroPlaceholder() {
    SkeletonGroup("Загружается витрина") {
        Column(Modifier.widthIn(max = 720.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            SectionHeader("Что посмотреть", Modifier.fillMaxWidth().padding(horizontal = 20.dp))
            Spacer(Modifier.height(16.dp))
            FeaturedGeometry { width ->
                Box(Modifier.height(width / 0.7f + 12.dp), contentAlignment = Alignment.Center) {
                    Shimmer(Modifier.width(width).aspectRatio(0.7f), AniMixTheme.shapes.large)
                }
            }
            Column(Modifier.width(220.dp).padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                SkeletonText(AniMixTheme.type.heading)
                Spacer(Modifier.height(4.dp))
                SkeletonText(AniMixTheme.type.caption, fraction = 0.65f)
            }
            Spacer(Modifier.height(36.dp))
        }
    }
}

/**
 * A newer release from GitHub, as a dialog over the app once per launch: the version with the app's own
 * mark, why it is worth installing, what changed, and one clear «Обновить сейчас». «Позже» is a quiet
 * text action and hides the dialog until the next launch; meanwhile the update waits in «Настройки».
 */
@Composable
fun UpdateDialog(graph: AppGraph) {
    val state by graph.updates.state.collectAsState()
    var later by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { graph.updates.check() }
    val update = state.available ?: return
    if (later == update.version && !state.downloading && state.message == null) return
    AniMixDialog({ if (!state.downloading) later = update.version }) {
            UpdateDetails(graph, hero = true)
            Spacer(Modifier.height(20.dp))
            PrimaryButton(if (state.downloading) "Скачиваем · ${(state.progress * 100).toInt()} %" else "Обновить сейчас",
                graph.updates::install, Modifier.fillMaxWidth(), icon = AniMixIcons.Download, enabled = !state.downloading)
            Spacer(Modifier.height(4.dp))
            val laterInteraction = remember { MutableInteractionSource() }
            Box(Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(AniMixTheme.shapes.pill)
                .clickable(laterInteraction, androidx.compose.foundation.LocalIndication.current, enabled = !state.downloading,
                    role = androidx.compose.ui.semantics.Role.Button) { later = update.version },
                contentAlignment = Alignment.Center) {
                Txt("Напомнить при следующем запуске", AniMixTheme.type.label,
                    color = if (state.downloading) AniMixTheme.colors.textMuted else AniMixTheme.colors.textSecondary)
            }
    }
}

/**
 * The update: the app's mark and the new version next to the installed one, a short reason to keep the
 * app current (stronger when several releases were skipped), what changed (three lines, the rest on
 * request), what installing will do on this platform, download progress and errors. [hero] is the dialog;
 * «Настройки» shows the same in a panel.
 */
@Composable
fun UpdateDetails(graph: AppGraph, hero: Boolean = false) {
    val colors = AniMixTheme.colors
    val state by graph.updates.state.collectAsState()
    val settings by graph.settings.state.collectAsState()
    val level by graph.level.collectAsState()
    val update = state.available ?: return
    Row(verticalAlignment = Alignment.CenterVertically) {
        // The same mark as on the device's home screen and in «О приложении»: the update is for this app.
        val icon = settings.appIcon.at(level.level)
        val markSize = if (hero) 56.dp else 44.dp
        androidx.compose.foundation.Image(
            if (icon == app.animix.core.AppIcon.Classic) org.jetbrains.compose.resources.painterResource(app.animix.resources.Res.drawable.animix_logo)
            else app.animix.ui.components.appIconPainter(icon), null,
            Modifier.size(markSize).then(if (hero) Modifier.accentGlow(AniMixTheme.shapes.medium, strength = 0.16f) else Modifier))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Txt("Доступно обновление", AniMixTheme.type.micro, color = colors.accentText)
            Txt("AniMix ${update.label}", if (hero) AniMixTheme.type.heading else AniMixTheme.type.subheading, maxLines = 1)
            val name = update.title.takeUnless { it.isBlank() || it.trim() == "AniMix ${update.label}" || it.trim() == "v${update.version}-re" }
            name?.let { Txt(it, AniMixTheme.type.caption, maxLines = 2) }
        }
    }
    Spacer(Modifier.height(10.dp))
    val size = update.asset.size.takeIf { it > 0 }?.let { " · ${(it + 524_288) / 1_048_576} МБ" }.orEmpty()
    Txt("Сейчас установлена ${app.animix.data.AppRelease.version}$size", AniMixTheme.type.micro, color = colors.textSecondary)
    Spacer(Modifier.height(14.dp))
    // Why to install: plain words, one soft accent block — the only emphasis besides the button.
    Row(Modifier.fillMaxWidth().clip(AniMixTheme.shapes.medium).background(colors.accentSoft).padding(12.dp), verticalAlignment = Alignment.Top) {
        Icon(AniMixIcons.Sparkle, null, Modifier.padding(top = 1.dp).size(16.dp), tint = colors.accent)
        Spacer(Modifier.width(10.dp))
        Txt(if (update.behind > 1) "Вы пропустили обновлений: ${update.behind}. Это обновление включает их все — исправления ошибок и улучшения придут разом."
            else "Рекомендуем установить. Обновления исправляют ошибки и делают AniMix стабильнее, а с актуальной версией вы не пропустите крупные обновления и важные исправления.",
            AniMixTheme.type.caption, color = colors.textPrimary, modifier = Modifier.weight(1f))
    }
    val changes = remember(update.notes) { releaseChanges(update.notes) }
    if (changes.isNotEmpty()) {
        var expanded by remember(update.version) { mutableStateOf(false) }
        Spacer(Modifier.height(16.dp))
        Txt("Что изменилось", AniMixTheme.type.micro, color = colors.textSecondary)
        Spacer(Modifier.height(6.dp))
        (if (expanded) changes else changes.take(3)).forEach { change ->
            Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.Top) {
                Icon(AniMixIcons.Check, null, Modifier.padding(top = 2.dp).size(14.dp), tint = colors.accent)
                Spacer(Modifier.width(10.dp))
                Txt(change, AniMixTheme.type.caption, color = colors.textPrimary)
            }
        }
        if (changes.size > 3) Txt(if (expanded) "Свернуть" else "Ещё ${changes.size - 3}", AniMixTheme.type.label, color = colors.accent,
            modifier = Modifier.padding(top = 4.dp).clip(AniMixTheme.shapes.pill).clickable { expanded = !expanded }.padding(vertical = 6.dp))
    }
    Spacer(Modifier.height(12.dp))
    Txt(if (app.animix.core.Platform.name == "Android") "Откроется установщик Android. Списки, просмотр и настройки сохранятся."
        else "AniMix закроется, обновится и откроется снова. Списки, просмотр и настройки сохранятся.",
        AniMixTheme.type.micro, color = colors.textSecondary)
    if (state.downloading) {
        Spacer(Modifier.height(12.dp))
        ProgressLine(state.progress)
        if (!hero) Txt("Скачиваем · ${(state.progress * 100).toInt()} %", AniMixTheme.type.micro, modifier = Modifier.padding(top = 6.dp))
    }
    state.message?.let { Txt(it, AniMixTheme.type.caption, modifier = Modifier.padding(top = 10.dp)) }
}
/**
 * «Итоги года» under the quick chips, at the same place in every state: a quiet card with the way to
 * open them early until they open, then a pink banner in the hero's geometry until the last slide is
 * seen. After that they live on as the first quick chip (see [QuickFilters]).
 */
@Composable
private fun YearReviewCard(library: app.animix.data.library.LibraryData, access: app.animix.data.library.ReviewAccess, onOpen: (Int) -> Unit) {
    val colors = AniMixTheme.colors
    if (!access.open) {
        Row(
            Modifier.padding(horizontal = 20.dp).padding(bottom = 32.dp).fillMaxWidth().clip(AniMixTheme.shapes.large)
                .background(colors.surface).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(colors.accentSoft), contentAlignment = Alignment.Center) {
                Icon(AniMixIcons.Star, null, Modifier.size(20.dp), tint = colors.accent)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Txt("Итоги ${access.year} · с ${access.opensOn.day} декабря", AniMixTheme.type.bodyStrong)
                Txt("Досрочно — после ${access.titlesNeeded} тайтлов, досмотренных в AniMix", AniMixTheme.type.caption,
                    modifier = Modifier.padding(top = 2.dp))
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ProgressLine(access.titlesWatched.toFloat() / access.titlesNeeded, Modifier.weight(1f))
                    Spacer(Modifier.width(10.dp))
                    Txt("${access.titlesWatched} из ${access.titlesNeeded}", AniMixTheme.type.micro)
                }
            }
        }
        return
    }
    val posters = remember(library, access.year) {
        library.entries.values.sortedByDescending { entry ->
            entry.viewing.values.count { v -> v.completedAt?.let { app.animix.data.library.dayToDate(app.animix.core.localDayIndex(it)).year == access.year } == true }
        }.take(3).map { it.anime.posterUrl }
    }
    val interaction = remember { MutableInteractionSource() }
    Row(
        Modifier.padding(horizontal = 20.dp).padding(bottom = 32.dp).fillMaxWidth()
            .clip(AniMixTheme.shapes.large).background(colors.surfaceRaised).pressScale(interaction)
            .clickable(interaction, indication = androidx.compose.foundation.LocalIndication.current,
                role = Role.Button, onClickLabel = "Открыть итоги года") { onOpen(access.year) }
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Txt("Итоги ${access.year}", AniMixTheme.type.heading)
            Spacer(Modifier.height(4.dp))
            Txt(if (access.early) "Досрочный доступ" else "Ваш год в AniMix", AniMixTheme.type.caption, color = colors.textSecondary)
        }
        val artwork = posters.filterNotNull()
        if (artwork.isNotEmpty()) {
            Spacer(Modifier.width(12.dp))
            Box(Modifier.width(76.dp).height(64.dp), contentAlignment = Alignment.Center) {
                artwork.forEachIndexed { index, url ->
                    val offset = index - (artwork.size - 1) / 2f
                    RemoteImage(url, Modifier.width(40.dp).aspectRatio(0.7f).graphicsLayer {
                        rotationZ = offset * 10f
                        translationX = offset * 12.dp.toPx()
                    }, shape = AniMixTheme.shapes.small)
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        Icon(AniMixIcons.ChevronRight, null, Modifier.size(20.dp), tint = colors.accent)
    }
}
