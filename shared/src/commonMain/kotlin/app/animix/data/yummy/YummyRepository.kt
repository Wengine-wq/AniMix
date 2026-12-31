package app.animix.data.yummy

import app.animix.data.cache.ResponseCache
import app.animix.data.shikimori.CatalogQuery
import app.animix.model.Anime
import app.animix.model.AnimeDetail
import app.animix.model.AnimeSource
import app.animix.model.hasRussianTitle
import kotlinx.serialization.builtins.ListSerializer
import kotlin.time.Duration.Companion.hours
import app.animix.model.Dubbing
import app.animix.model.Episode
import app.animix.model.Review
import app.animix.model.SkipRange
import app.animix.model.WatchSource
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

class WatchSourceNotFound(title: String) : Exception("«$title» не найдено на YummyAnime")

/**
 * YummyAnime: the watch source for every title, and the catalog for titles
 * Shikimori does not have.
 */
class YummyRepository internal constructor(
    private val api: YummyApi,
    private val cache: ResponseCache,
) {
    suspend fun watchSource(anime: Anime, forceRefresh: Boolean = false): WatchSource =
        cache.get("yummy:source:${anime.key}", ttl = 15.minutes, WatchSource.serializer(), forceRefresh) {
            val (id, title) = if (anime.source == AnimeSource.Yummy) {
                anime.id to anime.title
            } else {
                findRelease(anime).let { it.anime_id to it.title }
            }
            WatchSource(yummyId = id, title = title, dubbings = groupDubbings(api.videos(id)))
        }

    /** Russian results with their public MAL ID when the source provides it. */
    suspend fun searchCatalog(text: String): List<Anime> {
        val query = text.trim()
        if (query.length < 2) return emptyList()
        return cache.get("yummy:catalog:${query.lowercase()}", ttl = 1.hours, ListSerializer(Anime.serializer())) {
            api.search(query, limit = 20).filter { it.title.isNotBlank() }.map { it.catalogCard() }
        }
    }

    internal suspend fun catalog(query: CatalogQuery, forceRefresh: Boolean): List<Anime> =
        cache.get("yummy:page:${query.cacheKey}", 1.hours, ListSerializer(Anime.serializer()), forceRefresh) {
            withTimeoutOrNull(7_500) { api.catalog(query).map { it.catalogCard() } }
                ?: error("Каталог YummyAnime не ответил")
        }

    internal suspend fun detailByMalId(anime: Anime, forceRefresh: Boolean = false): AnimeDetail? {
        val id = anime.malId ?: return null
        return withTimeoutOrNull(7_500) {
            val exact = releasesByMalIds(listOf(id), forceRefresh).firstOrNull() ?: return@withTimeoutOrNull null
            val card = exact.toDetail()
            val details = if (card.description.isBlank) detail(exact.anime_id, forceRefresh) else card
            details.copy(anime = details.anime.copy(id = id, source = AnimeSource.MyAnimeList))
        }
    }

    internal suspend fun russianTitles(ids: List<Int>): Map<Int, String> =
        ids.distinct().sorted().chunked(20).flatMap { idsInRequest ->
            releasesByMalIds(idsInRequest).mapNotNull { release ->
                val id = release.malId
                if (id != null && id in idsInRequest && release.title.hasRussianTitle()) id to release.title else null
            }
        }.toMap()

    private suspend fun releasesByMalIds(ids: List<Int>, forceRefresh: Boolean = false): List<YummyRelease> =
        cache.get("yummy:mal-ids:${ids.joinToString(",")}", 1.days, ListSerializer(YummyRelease.serializer()), forceRefresh) {
            api.byMalIds(ids).filter { it.malId in ids }
        }

    private fun YummyRelease.catalogCard(): Anime {
        val anime = toAnime()
        return (malId ?: shikimoriId)?.let { anime.copy(id = it, source = AnimeSource.MyAnimeList) } ?: anime
    }

    suspend fun supplement(anime: Anime): AnimeDetail? = anime.malId?.let { id ->
        val exact = releasesByMalIds(listOf(id)).firstOrNull()
        detail(exact?.anime_id ?: findRelease(anime).anime_id)
    }

    /** YummyAnime reviews of this anime, newest first. */
    suspend fun reviews(anime: Anime): List<Review> {
        val id = if (anime.source == AnimeSource.Yummy) anime.id else findRelease(anime).anime_id
        return cache.get("yummy:reviews:$id", ttl = 30.minutes, ListSerializer(Review.serializer())) {
            api.reviews(id).map { it.toReview() }.filterNot { it.body.isBlank }
        }
    }

    suspend fun detail(yummyId: Int, forceRefresh: Boolean = false): AnimeDetail =
        cache.get("yummy:detail:$yummyId", ttl = 30.minutes, AnimeDetail.serializer(), forceRefresh) {
            api.anime(yummyId).toDetail()
        }

    /** The YummyAnime release for a Shikimori anime, remembered for a month once found. */
    private suspend fun findRelease(anime: Anime): YummyRelease =
        cache.get("yummy:mal-release:${anime.id}", ttl = 30.days, YummyRelease.serializer()) {
            searchRelease(anime) ?: throw WatchSourceNotFound(anime.title)
        }

    private suspend fun searchRelease(anime: Anime): YummyRelease? {
        val titles = listOfNotNull(anime.title, anime.originalTitle, anime.englishTitle).distinct()
        var bestGuess: Pair<YummyRelease, Int>? = null
        var lastError: Throwable? = null
        var searched = false
        for (query in titles) {
            if (TitleMatcher.normalize(query).isBlank()) continue
            val results = try {
                api.search(query).also { searched = true }
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                lastError = error
                continue
            }
            results.firstOrNull { it.malId == anime.malId }?.let { return it }
            results.firstOrNull { it.malId == null && it.shikimoriId == anime.malId }?.let { return it }
            for (release in results) {
                if (release.malId != null || release.shikimoriId != null) continue
                val score = TitleMatcher.best(titles, listOf(release.title))
                val yearMatches = anime.year == null || release.year == null || anime.year == release.year
                if (score >= 90 && yearMatches && score > (bestGuess?.second ?: 0)) bestGuess = release to score
            }
        }
        // Every search failed: report the network problem rather than "not found".
        if (!searched && lastError != null) throw lastError
        return bestGuess?.first
    }

    internal companion object {
        /**
         * Groups Yummy's flat video list into one entry per (player, studio).
         * The same studio served by two players stays as two entries: their
         * episode URLs are not interchangeable.
         */
        fun groupDubbings(videos: List<YummyVideo>): List<Dubbing> {
            val groups = LinkedHashMap<String, MutableMap<String, Episode>>()
            val names = HashMap<String, Pair<String, String>>()
            for (video in videos) {
                val url = video.iframe_url?.trim().orEmpty()
                if (url.isEmpty()) continue
                val studio = video.data?.dubbing?.cleanPrefix("Озвучка ")?.ifBlank { null } ?: "Неизвестная озвучка"
                val player = video.data?.player?.cleanPrefix("Плеер ")?.ifBlank { null } ?: "Плеер"
                val key = "${player.lowercase()}|${studio.lowercase()}"
                names.getOrPut(key) { studio to player }
                val number = video.number?.trim()?.ifEmpty { null } ?: "1"
                groups.getOrPut(key) { LinkedHashMap() }.getOrPut(number) {
                    Episode(
                        number = number,
                        videoId = video.video_id,
                        iframeUrl = if (url.startsWith("//")) "https:$url" else url,
                        durationSeconds = video.duration?.takeIf { it > 0 },
                        opening = video.skips?.opening?.toRange(),
                        ending = video.skips?.ending?.toRange(),
                    )
                }
            }
            return groups.map { (key, episodes) ->
                val (studio, player) = names.getValue(key)
                Dubbing(studio = studio, player = player, episodes = episodes.values.sortedBy { it.sortKey })
            }.sortedWith(
                compareByDescending<Dubbing> { it.isKodik }.thenByDescending { it.episodes.size },
            )
        }

        private fun String.cleanPrefix(prefix: String) = trim().removePrefix(prefix).trim()

        private fun YummySkip.toRange(): SkipRange? {
            val start = time ?: return null
            val len = length ?: return null
            return if (start >= 0 && len > 0) SkipRange(start, len) else null
        }
    }
}
