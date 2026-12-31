package app.animix.data.mal

import app.animix.core.RichText
import app.animix.core.formatIsoDate
import app.animix.data.TitleLinks
import app.animix.data.cache.ResponseCache
import app.animix.data.shikimori.CatalogOrder
import app.animix.data.shikimori.CatalogQuery
import app.animix.model.*
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

/** MyAnimeList metadata from the read-only public Tenrai API. */
class MalCatalog internal constructor(
    private val http: HttpClient,
    private val cache: ResponseCache,
) {
    private val requests = Mutex()
    private val airing = AiringCatalog(http, cache)
    private var lastStart: TimeSource.Monotonic.ValueTimeMark? = null

    private suspend inline fun <reified T> get(path: String, parameters: Map<String, String> = emptyMap()): T {
        // Tenrai permits 120 public requests per minute, including concurrent screens and imports.
        requests.withLock {
            lastStart?.let { delay((525.milliseconds - it.elapsedNow()).coerceAtLeast(kotlin.time.Duration.ZERO)) }
            lastStart = TimeSource.Monotonic.markNow()
        }
        return withTimeoutOrNull(12_000) {
            http.get("$BASE/$path") { parameters.forEach { (key, value) -> parameter(key, value) } }.body<Envelope<T>>().data
        } ?: throw CatalogRequestTimeout()
    }

    suspend fun catalog(query: CatalogQuery, forceRefresh: Boolean = false): List<Anime> =
        cache.get(cacheKey(query), 1.hours, ListSerializer(Anime.serializer()), forceRefresh) {
            liveCatalog(query)
        }

    internal suspend fun liveCatalog(query: CatalogQuery): List<Anime> =
        get<List<MalEntry>>("anime", parameters(query)).map(MalEntry::toAnime)

    suspend fun detail(id: Int, forceRefresh: Boolean = false): AnimeDetail {
        val detail = cache.get("mal:detail:$id", 6.hours, AnimeDetail.serializer(), forceRefresh) {
            get<MalEntry>("anime/$id/full", mapOf("sfw" to "true")).toDetail()
        }
        return if (detail.anime.status != AnimeStatus.Ongoing) detail else {
            val (aired, next) = airingTiming(id)
            detail.copy(anime = detail.anime.copy(episodesAired = aired), nextEpisodeAt = next)
        }
    }

    suspend fun airingCards(ids: List<Int>): List<Anime> = byIds(ids).map { title ->
        if (title.status == AnimeStatus.Ongoing) title.copy(episodesAired = airingTiming(title.id).first) else title
    }

    private suspend fun airingTiming(id: Int): Pair<Int, String?> = try {
        withTimeoutOrNull(3_000) { airing.timing(id) } ?: (0 to null)
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (_: Exception) {
        0 to null
    }

    suspend fun byIds(ids: List<Int>): List<Anime> = ids.filter { it > 0 }.distinct().chunked(50).flatMap { batch ->
        get<List<MalEntry>>("anime", mapOf("ids" to batch.joinToString(","), "limit" to batch.size.toString(), "sfw" to "true"))
            .filter { it.mal_id in batch }.map(MalEntry::toAnime)
    }

    suspend fun similar(id: Int): List<Anime> =
        cache.get("mal:similar:$id", 1.days, ListSerializer(Anime.serializer())) {
            val entries = get<List<MalRecommendation>>("anime/$id/recommendations").take(24).map { it.entry }
            if (entries.isEmpty()) return@get emptyList()
            val full = byIds(entries.map { it.mal_id }).associateBy { it.id }
            entries.map { full[it.mal_id] ?: it.toAnime() }
        }

    suspend fun reviews(id: Int, page: Int = 1): List<Review> =
        cache.get("mal:reviews:$id:$page", 6.hours, ListSerializer(Review.serializer())) {
            get<List<MalReview>>("anime/$id/reviews", mapOf("page" to page.toString(), "spoilers" to "false"))
                .filter { !it.is_spoiler && !it.review.isNullOrBlank() }.map {
                    Review("mal${it.mal_id}", it.user?.username.orEmpty(), it.user?.images?.url,
                        RichText.plain(it.review.orEmpty()), it.score?.toDouble(), it.date?.let(::formatIsoDate).orEmpty(),
                        it.reactions?.overall, ReviewSource.MyAnimeList)
                }
        }

    fun genres(): List<Genre> = malCatalogFilters

    suspend fun ongoing(force: Boolean = false) = catalog(CatalogQuery(status = "ongoing", limit = 20), force)
    suspend fun popular(force: Boolean = false) = catalog(CatalogQuery(kinds = listOf("tv", "movie"), limit = 20), force)
    suspend fun topRated(force: Boolean = false) = catalog(CatalogQuery(order = CatalogOrder.Ranked, kinds = listOf("tv", "movie"), limit = 20), force)
    internal suspend fun matchTitles(text: String): List<MalEntry> =
        get("anime", mapOf("q" to text.take(300), "limit" to "8", "sfw" to "true"))

    internal companion object {
        const val BASE = "https://api.tenrai.org/v1"
        fun cacheKey(query: CatalogQuery) = "mal:${query.cacheKey}"
        fun parameters(query: CatalogQuery): Map<String, String> = buildMap {
            put("page", query.page.toString())
            put("limit", query.limit.coerceIn(1, 100).toString())
            put("sfw", "true")
            query.search?.trim()?.takeIf(String::isNotEmpty)?.let { put("q", it.take(300)) }
            // Preserve relevance for a plain search.
            if (query.search.isNullOrBlank() || query.order != CatalogOrder.Popularity) {
                val (field, sort) = when (query.order) {
                    CatalogOrder.Popularity -> "popularity" to "asc"
                    CatalogOrder.Ranked -> "score" to "desc"
                    CatalogOrder.AiredOn -> "start_date" to "desc"
                    CatalogOrder.Name -> "title" to "asc"
                }
                put("order_by", field)
                put("sort", sort)
            }
            if (query.kinds.isNotEmpty()) put("type", query.kinds.joinToString(","))
            when (query.status) {
                "ongoing" -> put("status", "airing")
                "released" -> put("status", "complete")
                "anons" -> put("status", "upcoming")
            }
            val season = query.season.orEmpty().split('_')
            if (season.size == 2 && season.first() in setOf("winter", "spring", "summer", "fall")) {
                put("season", season.first())
                put("season_year", season.last())
            } else if (season.size == 2 && season.all { it.toIntOrNull() != null }) {
                put("min_year", season.first())
                put("max_year", season.last())
            } else if (season.singleOrNull()?.toIntOrNull() != null) {
                put("year", season.single())
            }
            if (query.genreIds.isNotEmpty()) put("genres", query.genreIds.joinToString(","))
            query.studioId?.let { put("producers", it.toString()) }
        }
    }
}

@Serializable private data class Envelope<T>(val data: T)
private class CatalogRequestTimeout : Exception("Каталог MyAnimeList не ответил")
@Serializable internal data class MalImage(val image_url: String? = null, val large_image_url: String? = null)
@Serializable internal data class MalImages(val jpg: MalImage? = null, val webp: MalImage? = null) {
    val url get() = jpg?.large_image_url ?: jpg?.image_url ?: webp?.large_image_url ?: webp?.image_url
}
@Serializable internal data class MalTag(val mal_id: Int, val name: String)
@Serializable internal data class MalDate(val from: String? = null)
@Serializable internal data class MalPromo(val youtube_id: String? = null, val images: MalPromoImages? = null)
@Serializable internal data class MalPromoImages(val large_image_url: String? = null, val image_url: String? = null)
@Serializable internal data class MalRelation(val relation: String, val entry: List<MalReference> = emptyList())
@Serializable internal data class MalReference(
    val mal_id: Int, val name: String = "", val type: String? = null,
    val media_type: String? = null, val images: MalImages? = null,
) {
    fun toAnime() = Anime.placeholder(mal_id).copy(title = name, originalTitle = name, posterUrl = images?.url,
        kind = AnimeKind.from(media_type?.lowercase()?.replace(' ', '_')))
}
@Serializable private data class MalRecommendation(val entry: MalReference)
@Serializable private data class MalReview(
    val mal_id: Int, val review: String? = null, val score: Int? = null, val date: String? = null,
    val is_spoiler: Boolean = false, val user: MalUser? = null, val reactions: MalReactions? = null,
)
@Serializable private data class MalUser(val username: String? = null, val images: MalImages? = null)
@Serializable private data class MalReactions(val overall: Int? = null)

@Serializable
internal data class MalEntry(
    val mal_id: Int,
    val title: String,
    val title_english: String? = null,
    val title_japanese: String? = null,
    val title_synonyms: List<String> = emptyList(),
    val images: MalImages? = null,
    val type: String? = null,
    val status: String? = null,
    val airing: Boolean = false,
    val score: Double? = null,
    val synopsis: String? = null,
    val duration: String? = null,
    val rating: String? = null,
    val year: Int? = null,
    val aired: MalDate? = null,
    val episodes: Int? = null,
    val genres: List<MalTag> = emptyList(),
    val themes: List<MalTag> = emptyList(),
    val studios: List<MalTag> = emptyList(),
    val relations: List<MalRelation> = emptyList(),
    val trailer: MalPromo? = null,
) {
    val date get() = aired?.from?.take(10)

    fun toAnime(): Anime {
        val airStatus = when (status?.lowercase()) {
            "finished airing" -> AnimeStatus.Released
            "currently airing" -> AnimeStatus.Ongoing
            "not yet aired" -> AnimeStatus.Announced
            else -> if (airing) AnimeStatus.Ongoing else AnimeStatus.Unknown
        }
        val count = episodes?.coerceAtLeast(0) ?: 0
        return Anime(mal_id, title, title, title_english,
            images?.url, score?.takeIf { it > 0 }, AnimeKind.from(type?.lowercase()?.replace(' ', '_')), airStatus, count,
            if (airStatus == AnimeStatus.Released) count else 0,
            year ?: date?.take(4)?.toIntOrNull(), (genres + themes).map { it.label }.distinct())
    }

    fun toDetail(): AnimeDetail {
        val related = TitleLinks.orderRelated(relations.flatMap { relation ->
            relation.entry.filter { it.type == "anime" }.map { entry ->
                val kind = relation.relation.lowercase().replace('-', '_').replace(' ', '_')
                TitleLinks.Related(entry.toAnime(), kind, relationLabels[kind])
            }
        })
        val minutes = duration?.let { text ->
            val hours = Regex("(\\d+)\\s*hr").find(text)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            val mins = Regex("(\\d+)\\s*min").find(text)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            (hours * 60 + mins).takeIf { it > 0 }
        }
        return AnimeDetail(toAnime(), synopsis?.let(RichText::plain) ?: RichText.Empty,
            minutes, rating?.substringBefore(" - "), studios.map { it.name }, emptyList(), null, related.map { it.anime },
            relatedLabels = related.mapNotNull { item -> item.label?.let { item.anime.key to it } }.toMap(),
            studioLinks = studios.map { Studio(it.mal_id, it.name) },
            trailer = trailer?.youtube_id?.takeIf { it.matches(Regex("[A-Za-z0-9_-]{11}")) }?.let { id ->
                Trailer("https://www.youtube.com/watch?v=$id", trailer.images?.large_image_url ?: trailer.images?.image_url)
            })
    }
}

private val relationLabels = mapOf(
    "prequel" to "Предыстория", "sequel" to "Продолжение", "parent_story" to "Основная история",
    "side_story" to "Побочная история", "alternative_version" to "Альтернативная версия",
    "spin_off" to "Спин-офф", "summary" to "Краткий пересказ",
)

private val malGenreIds = setOf(1, 2, 4, 5, 7, 8, 10, 14, 22, 24, 26, 28, 30, 36, 37, 41, 46, 47)
private val malDemographicIds = setOf(15, 25, 27, 42, 43)

internal fun MalTag.toFilter() = Genre(mal_id.toString(), label, mal_id in malDemographicIds,
    isTheme = mal_id !in malGenreIds && mal_id !in malDemographicIds)

private val MalTag.label: String get() = malTagTranslations[mal_id] ?: name
private val malTagTranslations = mapOf(
    1 to "Экшен", 2 to "Приключения", 3 to "Гонки", 4 to "Комедия", 5 to "Авангард",
    6 to "Мифология", 7 to "Детектив", 8 to "Драма", 9 to "Этти", 10 to "Фэнтези",
    11 to "Стратегические игры", 12 to "Хентай", 13 to "История", 14 to "Ужасы", 15 to "Для детей",
    17 to "Боевые искусства", 18 to "Меха", 19 to "Музыка", 20 to "Пародия", 21 to "Самураи",
    22 to "Романтика", 23 to "Школа", 24 to "Научная фантастика", 25 to "Сёдзё", 26 to "Сёдзё-ай",
    27 to "Сёнэн", 28 to "Сёнэн-ай", 29 to "Космос", 30 to "Спорт", 31 to "Суперспособности",
    32 to "Вампиры", 35 to "Гарем", 36 to "Повседневность", 37 to "Сверхъестественное", 38 to "Военное",
    39 to "Расследования", 40 to "Психология", 41 to "Триллер", 42 to "Сэйнэн", 43 to "Дзёсэй",
    46 to "Обладатели наград", 47 to "Кулинария", 48 to "Работа", 49 to "Эротика",
    50 to "Взрослые герои", 51 to "Антропоморфные персонажи", 52 to "Милые повседневные истории", 53 to "Воспитание детей",
    54 to "Единоборства", 55 to "Хулиганы", 56 to "Образование", 57 to "Гэги", 58 to "Жестокость",
    59 to "Игры с высокими ставками", 60 to "Девушки-айдолы", 61 to "Парни-айдолы", 62 to "Исэкай",
    63 to "Иясикэй", 64 to "Любовный многоугольник", 65 to "Магическая смена пола", 66 to "Махо-сёдзё",
    67 to "Медицина", 68 to "Организованная преступность", 69 to "Культура отаку", 70 to "Сценические искусства",
    71 to "Питомцы", 72 to "Реинкарнация", 73 to "Обратный гарем", 74 to "Нерешительные отношения",
    75 to "Шоу-бизнес", 76 to "Выживание", 77 to "Командный спорт", 78 to "Путешествия во времени",
    79 to "Видеоигры", 80 to "Изобразительное искусство", 81 to "Переодевание", 82 to "Городское фэнтези", 83 to "Злодейка",
)

private val malCatalogFilters = malTagTranslations.entries.asSequence()
    .filterNot { it.key in setOf(9, 12, 49) }
    .map { (id, name) -> MalTag(id, name).toFilter() }
    .sortedBy { it.title }.toList()
