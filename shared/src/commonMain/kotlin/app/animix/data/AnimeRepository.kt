package app.animix.data

import app.animix.core.RichText
import app.animix.core.CatalogSource
import app.animix.data.shikimori.CatalogQuery
import app.animix.data.shikimori.CatalogOrder
import app.animix.data.shikimori.ShikimoriRepository
import app.animix.data.mal.MalCatalog
import app.animix.data.yummy.TitleMatcher
import app.animix.data.yummy.YummyRepository
import app.animix.model.Anime
import app.animix.model.AnimeDetail
import app.animix.model.AnimeSource
import app.animix.model.AnimeKind
import app.animix.model.AnimeStatus
import app.animix.model.Review
import app.animix.model.hasRussianTitle
import app.animix.model.withRussianTitle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeoutOrNull

/**
 * AniMix uses MAL identities, with Russian browsing from YummyAnime and detailed MyAnimeList metadata.
 * Screens talk to this instead of to either source directly.
 */
class AnimeRepository(
    private val mal: MalCatalog,
    private val yummy: YummyRepository,
    private val shikimori: ShikimoriRepository? = null,
    private val source: () -> CatalogSource = { CatalogSource.MyAnimeList },
) {
    private val selectedShikimori get() = shikimori.takeIf { source() == CatalogSource.Shikimori }

    internal fun forCatalog(selected: CatalogSource) = AnimeRepository(mal, yummy, shikimori) { selected }

    suspend fun genres() = selectedShikimori?.genres() ?: mal.genres()

    suspend fun airingCards(ids: List<Int>) = selectedShikimori?.byIds(ids) ?: mal.airingCards(ids)

    /** A settings check reports the selected server's current answer, including when the cache could hide a failure. */
    suspend fun checkCatalog(selected: CatalogSource): Boolean {
        val query = CatalogQuery(limit = 1)
        val result = when (selected) {
            CatalogSource.MyAnimeList -> mal.liveCatalog(query)
            CatalogSource.Shikimori -> checkNotNull(shikimori) { "Источник Shikimori недоступен" }.liveCatalog(query)
        }
        return result.isNotEmpty()
    }

    /** Returns the base search results through [onBase] while the Russian supplement is loading. */
    suspend fun catalog(query: CatalogQuery, forceRefresh: Boolean = false, onBase: ((List<Anime>) -> Unit)? = null): List<Anime> = coroutineScope {
        selectedShikimori?.let { return@coroutineScope it.catalog(query, forceRefresh).also { list -> onBase?.invoke(list) } }
        val text = query.search?.trim()?.takeIf(String::isNotEmpty)
        if (text == null && query.genreIds.isEmpty() && query.studioId == null &&
            (query.season == null || query.season.toIntOrNull() != null)) {
            val page = withRussianTitles(available { yummy.catalog(query, forceRefresh) }
                .getOrElse { mal.catalog(query, forceRefresh) })
            onBase?.invoke(page)
            return@coroutineScope page
        }
        val supplement = if (text != null && query.page == 1 && query.genreIds.isEmpty() && query.studioId == null && query.season == null) {
            async {
                withTimeoutOrNull(22_000) { available { yummy.searchCatalog(text) }.getOrNull() }.orEmpty().filter { candidate ->
                    (query.kinds.isEmpty() || query.kinds.any { AnimeKind.from(it) == candidate.kind }) &&
                        (query.status == null || AnimeStatus.from(query.status) == candidate.status)
                }
            }
        } else null
        val primary = async { available { mal.catalog(query, forceRefresh) } }
        if (supplement != null && onBase != null) {
            select<Unit> {
                primary.onAwait { }
                supplement.onAwait { if (it.isNotEmpty()) onBase(it) }
            }
        }
        val result = primary.await()
        val base = withRussianTitles(result.getOrDefault(emptyList()))
        onBase?.invoke(base)
        val matches = supplement?.await().orEmpty()
        if (result.isFailure && matches.isEmpty()) return@coroutineScope result.getOrThrow()
        val russian = matches.associateBy { it.key }
        val localized = base.map { item -> item.withRussianTitle(item.title, russian[item.key]?.title) }
        val seen = base.mapTo(HashSet()) { it.key }
        val needle = TitleMatcher.normalize(text.orEmpty())
        val (close, rest) = matches.filter { seen.add(it.key) }.partition {
            TitleMatcher.normalize(it.title).startsWith(needle) || TitleMatcher.score(needle, it.title) >= 70
        }
        close + localized + rest
    }

    suspend fun ongoing(force: Boolean) = catalog(CatalogQuery(status = "ongoing", limit = 20), force)
    suspend fun popular(force: Boolean) = catalog(CatalogQuery(kinds = listOf("tv", "movie"), limit = 20), force)
    suspend fun topRated(force: Boolean) = catalog(CatalogQuery(order = CatalogOrder.Ranked,
        kinds = listOf("tv", "movie"), limit = 20), force)

    suspend fun similar(anime: Anime, library: app.animix.data.library.LibraryData? = null): List<Anime> {
        val id = anime.malId ?: return emptyList()
        selectedShikimori?.let { catalog ->
            val candidates = catalog.similar(id)
            val detail = available { catalog.detail(id) }.getOrNull()
            return TitleLinks.rankSimilar(detail?.anime ?: anime, candidates,
                franchise = detail?.related.orEmpty().map { it.key }.toSet(), library = library)
        }
        val candidates = mal.similar(id)
        if (candidates.isEmpty()) return emptyList()
        val detail = available { mal.detail(id) }.getOrNull()
        return withRussianTitles(TitleLinks.rankSimilar(detail?.anime ?: anime, candidates,
            franchise = detail?.related.orEmpty().map { it.key }.toSet(), library = library))
    }

    private inline fun <T> available(block: () -> T): Result<T> = try {
        Result.success(block())
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (error: Exception) {
        Result.failure(error)
    }

    suspend fun yummyReviews(anime: Anime): List<Review> = yummy.reviews(anime)

    suspend fun malReviews(anime: Anime, page: Int = 1): List<Review> =
        anime.malId?.let { mal.reviews(it, page) }.orEmpty()

    suspend fun shikimoriDiscussion(anime: Anime, page: Int = 1): List<Review> {
        val catalog = selectedShikimori ?: return emptyList()
        val id = anime.malId ?: return emptyList()
        val topic = catalog.detail(id).topicId ?: return emptyList()
        return catalog.discussion(topic, page)
    }

    private suspend fun withRussianTitles(items: List<Anime>): List<Anime> {
        val ids = items.mapNotNull { item -> item.malId.takeUnless { item.title.hasRussianTitle() } }
        if (ids.isEmpty()) return items
        val titles = available { withTimeoutOrNull(3_000) { yummy.russianTitles(ids) } }.getOrNull().orEmpty()
        return items.map { item -> item.withRussianTitle(item.title, item.malId?.let(titles::get)) }
    }

    suspend fun detail(anime: Anime, forceRefresh: Boolean = false): AnimeDetail = when (anime.source) {
        AnimeSource.MyAnimeList -> coroutineScope {
            selectedShikimori?.let { catalog ->
                val detail = catalog.detail(anime.id, forceRefresh)
                return@coroutineScope detail.copy(
                    anime = detail.anime.withRussianTitle(detail.anime.title, anime.title),
                    description = russianSynopsis(detail.description),
                )
            }
            val localized = async { available { yummy.detailByMalId(anime, forceRefresh) }.getOrNull() }
            val detail = available { mal.detail(anime.id, forceRefresh) }.getOrElse { failure ->
                localized.await() ?: throw failure
            }
            val russian = localized.await()
            detail.copy(
                anime = detail.anime.withRussianTitle(anime.title, russian?.anime?.title, detail.anime.title),
                description = russianSynopsis(russian?.description, detail.description),
                screenshots = russian?.screenshots.orEmpty().ifEmpty { detail.screenshots },
                related = withRussianTitles(detail.related),
            )
        }
        AnimeSource.Yummy -> yummy.detail(anime.id, forceRefresh).let { it.copy(description = russianSynopsis(it.description)) }
    }
}

internal fun russianSynopsis(vararg candidates: RichText?): RichText =
    candidates.firstOrNull { candidate ->
        val text = candidate?.plain.orEmpty()
        text.count { it in 'А'..'я' || it == 'Ё' || it == 'ё' } > text.count { it in 'A'..'Z' || it in 'a'..'z' }
    } ?: RichText.Empty
