package app.animix

import app.animix.core.AppJson
import app.animix.core.CatalogSource
import app.animix.core.DiskStore
import app.animix.data.AnimeRepository
import app.animix.data.cache.ResponseCache
import app.animix.data.mal.MalCatalog
import app.animix.data.shikimori.*
import app.animix.data.yummy.*
import app.animix.model.Anime
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.*
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import kotlinx.serialization.builtins.ListSerializer
import kotlin.random.Random
import kotlin.test.*
import kotlin.time.Duration.Companion.hours

class CatalogAvailabilityTest {
    private fun client(handler: MockRequestHandler) = HttpClient(MockEngine(handler)) {
        install(ContentNegotiation) { json(AppJson) }
    }

    @Test fun availabilityReportsLiveProviderEvenWhenThereIsACachedPage() = runTest { withContext(Dispatchers.Default) {
        val disk = DiskStore("build/test-catalog-live-${Random.nextInt(1_000_000_000)}")
        val cache = ResponseCache(disk)
        val content = headersOf(HttpHeaders.ContentType, "application/json")
        val cached = listOf(Anime.placeholder(21))
        val query = CatalogQuery(limit = 1)
        cache.get(query.cacheKey, 1.hours, ListSerializer(Anime.serializer())) { cached }
        val http = client { request ->
            when (request.url.host) {
                "shikimori.io" -> throw IllegalStateException("Сервер каталога сейчас недоступен")
                "api.tenrai.org" -> respond("""{"data":[{"mal_id":21,"title":"One Piece"}]}""", headers = content)
                else -> error("The selected source must be checked directly")
            }
        }
        try {
            val repository = AnimeRepository(MalCatalog(http, cache), YummyRepository(YummyApi(http), cache),
                ShikimoriRepository(ShikimoriApi(http), cache)) { CatalogSource.Shikimori }
            assertEquals(cached, repository.catalog(query))
            assertFailsWith<Exception> { repository.checkCatalog(CatalogSource.Shikimori) }
            assertTrue(repository.checkCatalog(CatalogSource.MyAnimeList))
        } finally { http.close(); disk.clear() }
    } }

    @Test fun browsingStartsWithRussianResultsAndFallsBackWithSameIdentity() = runTest { withContext(Dispatchers.Default) {
        val disk = DiskStore("build/test-catalog-fallback-${Random.nextInt(1_000_000_000)}")
        val cache = ResponseCache(disk)
        var malRequests = 0
        var russianCatalogAvailable = true
        val http = client { request ->
            if (request.url.host == "api.tenrai.org") {
                malRequests++
                return@client respond("""{"data":[{"mal_id":21,"title":"One Piece"}]}""", HttpStatusCode.OK,
                    headersOf(HttpHeaders.ContentType, "application/json"))
            }
            check(russianCatalogAvailable) { "YummyAnime is unavailable" }
            assertEquals("1", request.url.parameters["status"])
            respond("""{"response":[{"anime_id":1512,"title":"Ван-Пис","remote_ids":{"myanimelist_id":21}}]}""", HttpStatusCode.OK)
        }
        try {
            val repository = AnimeRepository(MalCatalog(http, cache), YummyRepository(YummyApi(http), cache))
            assertEquals("Ван-Пис", repository.ongoing(false).single().title)
            assertEquals(0, malRequests)
            russianCatalogAvailable = false
            var displayed: List<Anime>? = null
            val page = repository.catalog(CatalogQuery(status = "ongoing"), onBase = { displayed = it })
            assertEquals("s21", page.single().key)
            assertEquals(page, displayed)
            assertEquals(1, malRequests)
        } finally { http.close(); disk.clear() }
    } }

    @Test fun primaryResultsAreVisibleWhileYummyStillLoads() = runTest { withContext(Dispatchers.Default) {
        val disk = DiskStore("build/test-catalog-${Random.nextInt(1_000_000_000)}")
        val cache = ResponseCache(disk)
        val query = CatalogQuery(search = "Фрирен")
        val primary = listOf(Anime.placeholder(52991).copy(title = "Фрирен"))
        cache.get(MalCatalog.cacheKey(query), 1.hours, ListSerializer(Anime.serializer())) { primary }
        val release = CompletableDeferred<Unit>()
        val waiting = CompletableDeferred<Unit>()
        val http = client {
            waiting.complete(Unit)
            release.await()
            respond("""{"response":[{"anime_id":17,"title":"Фрирен: дополняющий тайтл"}]}""", HttpStatusCode.OK)
        }
        try {
            val repository = AnimeRepository(MalCatalog(http, cache), YummyRepository(YummyApi(http), cache))
            val visible = CompletableDeferred<List<Anime>>()
            val request = async { repository.catalog(query, onBase = { visible.complete(it) }) }
            assertEquals(primary, visible.await())
            waiting.await()
            assertFalse(request.isCompleted)
            release.complete(Unit)
            val combined = request.await()
            assertEquals(listOf("y17", "s52991"), combined.map { it.key })
            assertEquals(primary.single(), combined.last())
        } finally { http.close(); disk.clear() }
    } }

    @Test fun RussianSearchReturnsBothUnmappedAndMALLinkedTitles() = runTest { withContext(Dispatchers.Default) {
        val disk = DiskStore("build/test-catalog-yummy-${Random.nextInt(1_000_000_000)}")
        val cache = ResponseCache(disk)
        val query = CatalogQuery(search = "Уникальный")
        cache.get(MalCatalog.cacheKey(query), 1.hours, ListSerializer(Anime.serializer())) { emptyList() }
        val http = client {
            respond("""{"response":[{"anime_id":18,"title":"Уникальный тайтл"},{"anime_id":19,"title":"Уже в основе","remote_ids":{"shikimori_id":52991}}]}""", HttpStatusCode.OK)
        }
        try {
            val repository = AnimeRepository(MalCatalog(http, cache), YummyRepository(YummyApi(http), cache))
            assertEquals(listOf("y18", "s52991"), repository.catalog(query).map { it.key })
        } finally { http.close(); disk.clear() }
    } }

    @Test fun filteredResultsAlreadyHaveRussianNamesAndTheDetailKeepsThem() = runTest { withContext(Dispatchers.Default) {
        val disk = DiskStore("build/test-catalog-russian-names-${Random.nextInt(1_000_000_000)}")
        val cache = ResponseCache(disk)
        val http = client { request ->
            if (request.url.host == "api.tenrai.org") {
                val title = """{"mal_id":16498,"title":"Shingeki no Kyojin","title_english":"Attack on Titan","synopsis":"Humanity lives behind the walls."}"""
                val data = if (request.url.encodedPath.endsWith("/full")) title else "[$title]"
                return@client respond("""{"data":$data}""", headers = headersOf(HttpHeaders.ContentType, "application/json"))
            }
            assertEquals("ru", request.headers["Lang"])
            assertEquals("16498", request.url.parameters["mal_ids"])
            respond("""{"response":[
                {"anime_id":1,"title":"Другое аниме","remote_ids":{"myanimelist_id":1}},
                {"anime_id":2,"title":"Атака титанов","description":"[b]Люди[/b] живут за стенами.","remote_ids":{"myanimelist_id":16498}}
            ]}""")
        }
        try {
            val repository = AnimeRepository(MalCatalog(http, cache), YummyRepository(YummyApi(http), cache))
            var displayed: List<Anime>? = null
            val result = repository.catalog(CatalogQuery(genreIds = listOf("8")), onBase = { displayed = it }).single()
            assertEquals("Атака титанов", displayed?.single()?.title)
            assertEquals("Attack on Titan", result.englishTitle)
            val detail = repository.detail(Anime.placeholder(16498))
            assertEquals("Атака титанов", detail.anime.title)
            assertEquals("Люди живут за стенами.", detail.description.plain)
            assertEquals("Атака титанов", repository.detail(result).anime.title)
        } finally { http.close(); disk.clear() }
    } }

    @Test fun optingIntoShikimoriReplacesCatalogAndDetailsWithoutChangingKeys() = runTest { withContext(Dispatchers.Default) {
        val disk = DiskStore("build/test-catalog-provider-${Random.nextInt(1_000_000_000)}")
        val cache = ResponseCache(disk)
        val query = CatalogQuery(search = "Ван-Пис", genreIds = listOf("1"))
        var source = CatalogSource.Shikimori
        val hosts = mutableListOf<String>()
        val http = client { request ->
            hosts += request.url.host
            val response = when (request.url.host) {
                "shikimori.io" -> """{"data":{"animes":[{"id":"21","name":"One Piece","russian":"Ван-Пис","description":"История команды пиратов."}]}}"""
                "api.tenrai.org" -> """{"data":[{"mal_id":21,"title":"One Piece"}]}"""
                else -> """{"response":[]}"""
            }
            respond(response, headers = headersOf(HttpHeaders.ContentType, "application/json"))
        }
        try {
            val repository = AnimeRepository(MalCatalog(http, cache), YummyRepository(YummyApi(http), cache),
                ShikimoriRepository(ShikimoriApi(http), cache)) { source }
            val title = repository.catalog(query).single()
            assertEquals("Ван-Пис", title.title)
            assertEquals("История команды пиратов.", repository.detail(title).description.plain)
            assertTrue(hosts.isNotEmpty())
            assertTrue(hosts.all { it == "shikimori.io" })
            source = CatalogSource.MyAnimeList
            assertEquals(title.key, repository.catalog(query).single().key)
            assertTrue("api.tenrai.org" in hosts)
        } finally { http.close(); disk.clear() }
    } }

    @Test fun cancellingTheSearchCancelsYummyInsteadOfReturningAnIncompleteSuccess() = runTest { withContext(Dispatchers.Default) {
        val disk = DiskStore("build/test-catalog-cancel-${Random.nextInt(1_000_000_000)}")
        val cache = ResponseCache(disk)
        val query = CatalogQuery(search = "Фрирен")
        cache.get(MalCatalog.cacheKey(query), 1.hours, ListSerializer(Anime.serializer())) { listOf(Anime.placeholder(52991).copy(title = "Фрирен")) }
        val waiting = CompletableDeferred<Unit>()
        val cancelled = CompletableDeferred<Unit>()
        val http = client {
            waiting.complete(Unit)
            try { awaitCancellation() } finally { cancelled.complete(Unit) }
        }
        try {
            val repository = AnimeRepository(MalCatalog(http, cache), YummyRepository(YummyApi(http), cache))
            val request = async { repository.catalog(query) }
            waiting.await()
            request.cancelAndJoin()
            cancelled.await()
            assertTrue(request.isCancelled)
        } finally { http.close(); disk.clear() }
    } }
}
