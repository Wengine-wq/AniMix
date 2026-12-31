package app.animix.data.mal

import app.animix.data.cache.ResponseCache
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import kotlinx.serialization.Serializable
import kotlin.time.Clock
import kotlin.time.Instant
import kotlin.time.Duration.Companion.hours

/** Episode timing is separate from MAL's planned total. The mapping must match the requested MAL entry. */
internal class AiringCatalog(private val http: HttpClient, private val cache: ResponseCache) {
    suspend fun timing(id: Int): Pair<Int, String?> {
        val episodes = cache.get("mal:airing:$id", 1.hours, AiringResponse.serializer()) {
            http.get("https://api.ani.zip/mappings") { parameter("mal_id", id) }.body<AiringResponse>().let { response ->
                if (response.mappings?.mal_id == id) response else AiringResponse()
            }
        }.episodes
        val now = Clock.System.now()
        val timed = episodes.mapNotNull { (label, episode) ->
            val number = label.toIntOrNull()?.takeIf { it > 0 } ?: return@mapNotNull null
            val at = episode.airDateUtc?.let { runCatching { Instant.parse(it) }.getOrNull() }
                ?: return@mapNotNull null
            number to at
        }
        return (timed.filter { it.second <= now }.maxOfOrNull { it.first } ?: 0) to
            timed.filter { it.second > now }.minByOrNull { it.second }?.second?.toString()
    }
}

@Serializable private data class AiringResponse(
    val mappings: AiringMapping? = null,
    val episodes: Map<String, AiringEpisode> = emptyMap(),
)
@Serializable private data class AiringMapping(val mal_id: Int? = null)
@Serializable private data class AiringEpisode(val airDateUtc: String? = null)
