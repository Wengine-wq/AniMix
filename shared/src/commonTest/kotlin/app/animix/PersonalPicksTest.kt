package app.animix

import app.animix.core.AppJson
import app.animix.core.CatalogSource
import app.animix.core.DiskStore
import app.animix.data.AnimeRepository
import app.animix.data.PersonalPickPlan
import app.animix.data.Recommendations
import app.animix.data.cache.ResponseCache
import app.animix.data.library.LibraryData
import app.animix.data.library.LibraryEntry
import app.animix.data.library.ListStatus
import app.animix.data.library.ProfileLevel
import app.animix.data.mal.MalCatalog
import app.animix.data.yummy.YummyApi
import app.animix.data.yummy.YummyRepository
import app.animix.model.Anime
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class PersonalPicksTest {
    @Test
    fun returningAndRestartingUseLocalPicksAndExcludeNewlyListedTitles() = runTest {
        withContext(Dispatchers.Default) {
            val disk = DiskStore("build/test-personal-picks-${Random.nextInt(1_000_000_000)}")
            var requests = 0
            var nextId = 21
            val http = HttpClient(MockEngine { request ->
                assertEquals("api.tenrai.org", request.url.host)
                assertEquals("1", request.url.parameters["genres"])
                requests++
                respond(
                    """{"data":[{"mal_id":$nextId,"title":"Приключение","type":"TV","score":8,
                        "genres":[{"mal_id":1,"name":"Action"}]}]}""",
                    headers = headersOf(HttpHeaders.ContentType, "application/json"),
                )
            }) { install(ContentNegotiation) { json(AppJson) } }
            fun repository(): Recommendations {
                val cache = ResponseCache(disk)
                val anime = AnimeRepository(MalCatalog(http, cache), YummyRepository(YummyApi(http), cache))
                return Recommendations(anime, cache) { CatalogSource.MyAnimeList }
            }
            val watched = Anime.placeholder(12).copy(title = "Тайтл в библиотеке", genres = listOf("Экшен"))
            val library = LibraryData(entries = mapOf(watched.key to LibraryEntry(watched, status = ListStatus.Watching)))
            try {
                val recommendations = repository()
                var preview = emptyList<Int>()
                val first = recommendations.personal(library, onPreview = { preview = it.map { pick -> pick.anime.id } })
                assertEquals(listOf(21), preview)
                assertEquals(listOf(21), first.map { it.anime.id })
                assertEquals(first, recommendations.personal(library))

                val reopened = repository()
                assertEquals(first, reopened.personal(library))
                val anime = first.single().anime
                val listed = library.copy(entries = library.entries + (anime.key to LibraryEntry(anime, status = ListStatus.Planned)))
                assertEquals(emptyList(), reopened.personal(listed))
                assertEquals(1, requests)

                nextId = 22
                assertEquals(listOf(22), reopened.personal(library, forceRefresh = true).map { it.anime.id })
                assertEquals(2, requests)
                assertEquals(listOf(22), repository().personal(library).map { it.anime.id })
            } finally {
                http.close()
                disk.clear()
            }
        }
    }

    @Test
    fun cachePlanIgnoresSeekPositionButSeparatesCatalogs() {
        val anime = Anime.placeholder(12).copy(title = "Тайтл", genres = listOf("Экшен"))
        val entry = LibraryEntry(anime, favorite = true, episodePositions = mapOf("1" to 12_000L))
        val before = LibraryData(entries = mapOf(anime.key to entry))
        val after = before.copy(entries = mapOf(anime.key to entry.copy(episodePositions = mapOf("1" to 13_000L), updatedAt = 42)))
        val key = PersonalPickPlan(before, CatalogSource.MyAnimeList).key
        assertEquals(key, PersonalPickPlan(after, CatalogSource.MyAnimeList).key)
        assertNotEquals(key, PersonalPickPlan(after, CatalogSource.Shikimori).key)
    }

    @Test
    fun rewardProgressUsesTheExistingUnevenExperienceThresholds() {
        assertEquals(0f, ProfileLevel(1, 0, 0, 150).rewardFraction(1, 3))
        assertEquals(0.375f, ProfileLevel(2, 150, 0, 250).rewardFraction(1, 3))
        assertEquals(1f, ProfileLevel(3, 400, 0, 350).rewardFraction(1, 3))
        assertEquals(0.5f, ProfileLevel(3, 575, 175, 350).rewardFraction(3, 4))
    }
}
