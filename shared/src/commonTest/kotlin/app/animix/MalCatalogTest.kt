package app.animix

import app.animix.core.AppJson
import app.animix.core.DiskStore
import app.animix.data.cache.ResponseCache
import app.animix.data.mal.MalCatalog
import app.animix.data.mal.MalEntry
import app.animix.data.shikimori.CatalogOrder
import app.animix.data.shikimori.CatalogQuery
import app.animix.model.Anime
import app.animix.model.AnimeSource
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.random.Random
import kotlin.test.*

class MalCatalogTest {
    @Test fun oldProfilesAndNewCatalogCardsUseTheSameKey() {
        val old = AppJson.decodeFromString<Anime>("""
            {"id":5114,"title":"Стальной алхимик","originalTitle":"Fullmetal Alchemist","englishTitle":null,
             "posterUrl":null,"score":null,"kind":"Tv","status":"Released","episodes":64,
             "episodesAired":64,"year":2009,"genres":[],"source":"Shikimori"}
        """.trimIndent())
        val live = AppJson.decodeFromString<MalEntry>("""{"mal_id":5114,"title":"Fullmetal Alchemist"}""").toAnime()
        assertEquals(AnimeSource.MyAnimeList, old.source)
        assertEquals(5114, live.malId)
        assertEquals(old.key, live.key)
        val wire = AppJson.parseToJsonElement(AppJson.encodeToString(Anime.serializer(), live)).jsonObject
        assertTrue(wire["source"] == null || wire["source"]?.jsonPrimitive?.content == "Shikimori")
    }

    @Test fun catalogFiltersAndBatchLookupUseDocumentedParameters() = runTest {
        val params = MalCatalog.parameters(CatalogQuery(page = 2, limit = 30, status = "released", season = "fall_2026",
            kinds = listOf("tv", "movie"), genreIds = listOf("1", "10"), studioId = 9, order = CatalogOrder.Ranked))
        assertEquals("2", params["page"])
        assertEquals("tv,movie", params["type"])
        assertEquals("complete", params["status"])
        assertEquals("fall", params["season"])
        assertEquals("2026", params["season_year"])
        assertEquals("1,10", params["genres"])
        assertEquals("9", params["producers"])
        assertEquals("score", params["order_by"])
        assertEquals("asc", MalCatalog.parameters(CatalogQuery())["sort"])

        val store = DiskStore("build/test-mal-catalog-${Random.nextLong()}")
        val http = HttpClient(MockEngine(MockEngineConfig().apply {
            dispatcher = StandardTestDispatcher(testScheduler)
            addHandler { request ->
                assertEquals("api.tenrai.org", request.url.host)
                assertEquals("5114,7", request.url.parameters["ids"])
                respond("""{"data":[{"mal_id":5114,"title":"Fullmetal"},{"mal_id":99,"title":"Unrelated"}]}""",
                    headers = headersOf(HttpHeaders.ContentType, "application/json"))
            }
        })) { install(ContentNegotiation) { json(AppJson) } }
        try {
            assertEquals(listOf("s5114"), MalCatalog(http, ResponseCache(store)).byIds(listOf(5114, 7, 5114, -1)).map { it.key })
        } finally { http.close(); store.clear() }
    }

    @Test fun plannedEpisodeTotalIsNotTreatedAsAlreadyAired() {
        val mal = AppJson.decodeFromString<MalEntry>("""
            {"mal_id":7,"title":"Example","status":"Currently Airing","episodes":12,"duration":"1 hr 2 min",
             "genres":[{"mal_id":10,"name":"Fantasy"}]}
        """.trimIndent()).toDetail()
        assertEquals(12, mal.anime.episodes)
        assertEquals(0, mal.anime.episodesAired)
        assertEquals(62, mal.durationMinutes)
        assertEquals(listOf("Фэнтези"), mal.anime.genres)
    }
}
