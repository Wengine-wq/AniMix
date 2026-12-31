package app.animix.data.library

import app.animix.core.AppJson
import app.animix.core.DiskStore
import app.animix.core.nowMillis
import app.animix.core.takeCharacters
import app.animix.model.Anime
import app.animix.model.AnimeKind
import app.animix.model.AnimeSource
import app.animix.model.AnimeStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import okio.FileSystem
import okio.Path.Companion.toPath

/** Reads the overlay written by Qt 2.0 beta.1, alongside the 1.6 library under the same package. */
class QtBetaLibrary(private val root: String) {
    @Serializable
    internal data class Changes(
        val version: Int,
        val entries: Map<String, JsonObject> = emptyMap(),
        val releases: Map<String, JsonObject> = emptyMap(),
        val profile: JsonObject = JsonObject(emptyMap()),
    )

    internal suspend fun read(): Changes? = DiskStore("$root/new-sense").readChecked("changes.json")?.let { text ->
        AppJson.decodeFromString<Changes>(text).also { require(it.version == 1) { "Неподдерживаемая версия библиотеки Qt" } }
    }

    internal suspend fun merge(original: LibraryData, changes: Changes): LibraryData = withContext(Dispatchers.IO) {
        val entries = original.entries.toMutableMap()
        for ((key, row) in changes.entries) {
            val saved = entries[key]
            val anime = saved?.anime ?: changes.releases[key]?.toAnime(key) ?: continue
            val previous = saved ?: LibraryEntry(anime)
            val updatedAt = row.scalar("updatedAt")?.longOrNull ?: 0L
            val positions = previous.episodePositions.toMutableMap()
            val timestamps = previous.positionUpdatedAt.toMutableMap()
            (row["positions"] as? JsonObject).orEmpty().forEach { (number, value) ->
                val checkpoint = value as? JsonObject ?: return@forEach
                val episode = viewingKey(number)
                val time = checkpoint.scalar("time")?.longOrNull ?: return@forEach
                val position = checkpoint.scalar("ms")?.longOrNull ?: return@forEach
                if (time >= (timestamps[episode] ?: 0L) && position >= 0L) {
                    timestamps[episode] = time
                    if (position == 0L) positions.remove(episode) else positions[episode] = position
                }
            }
            val canApply = updatedAt >= previous.updatedAt
            val viewing = previous.viewing.toMutableMap()
            (row["viewing"] as? JsonObject).orEmpty().forEach { (number, record) ->
                val video = runCatching { AppJson.decodeFromJsonElement<EpisodeViewing>(record) }.getOrNull()
                    ?.takeIf { it.durationMs > 0 } ?: return@forEach
                val episode = viewingKey(number)
                val prior = viewing[episode]
                if (prior == null || canApply) viewing[episode] = video.copy(
                    ranges = mergeViewedRanges(prior?.ranges.orEmpty() + video.ranges, video.durationMs),
                    completedAt = listOfNotNull(prior?.completedAt, video.completedAt?.takeIf { it > 0L }).minOrNull(),
                )
            }
            val merged = previous.copy(
                status = if (canApply && "status" in row) ListStatus.entries.firstOrNull { it.name == row.string("status") } else previous.status,
                favorite = row.scalar("favorite")?.booleanOrNull?.takeIf { canApply } ?: previous.favorite,
                score = if (canApply && "score" in row) row.scalar("score")?.intOrNull?.takeIf { it in 1..10 } else previous.score,
                episodesWatched = row.scalar("episodesWatched")?.intOrNull?.takeIf { canApply && it >= 0 } ?: previous.episodesWatched,
                episodePositions = positions,
                positionUpdatedAt = timestamps,
                viewing = viewing,
                updatedAt = maxOf(previous.updatedAt, updatedAt),
            )
            if (merged.isEmpty) entries.remove(key) else entries[key] = merged
        }
        val profile = original.profile
        original.copy(entries = entries, profile = if (changes.profile.isEmpty()) profile else profile.copy(
            name = changes.profile.string("name")?.takeCharacters(ProfileNameLimit)?.takeIf(String::isNotBlank) ?: profile.name,
            about = changes.profile.string("about")?.takeCharacters(160) ?: profile.about,
            avatar = profileMedia(changes.profile, "avatarFile", profile.avatar),
            banner = profileMedia(changes.profile, "bannerFile", profile.banner),
            updatedAt = maxOf(profile.updatedAt, nowMillis()),
        ))
    }

    private fun profileMedia(profile: JsonObject, key: String, previous: ProfileMedia?): ProfileMedia? {
        val name = profile.string(key) ?: return previous
        if (name.isEmpty()) return null
        if (!name.matches(Regex("[A-Za-z0-9_-]+\\.(png|jpg)"))) return previous
        val fs = FileSystem.SYSTEM
        val source = "$root/new-sense/profile-media/$name".toPath()
        if (fs.metadataOrNull(source)?.isRegularFile != true) return previous
        val folder = "$root/profile-media".toPath()
        val targetName = "qt-$name"
        val target = folder / targetName
        fs.createDirectories(folder)
        if (!fs.exists(target)) {
            val temporary = folder / "$targetName.tmp"
            fs.copy(source, temporary)
            fs.atomicMove(temporary, target)
        }
        return ProfileMedia(localFileName = targetName)
    }

    private fun JsonObject.toAnime(key: String): Anime? {
        val id = key.drop(1).toIntOrNull()?.takeIf { it > 0 } ?: return null
        val source = when (key.firstOrNull()) {
            'y' -> AnimeSource.Yummy
            's' -> AnimeSource.MyAnimeList
            else -> return null
        }
        val boundId = when (source) {
            AnimeSource.Yummy -> scalar("anime_id")?.intOrNull
            AnimeSource.MyAnimeList -> field("remote_ids").scalar("shikimori_id")?.intOrNull
        }
        if (boundId != id) return null
        val title = string("title")?.takeIf(String::isNotBlank) ?: return null
        val poster = field("poster")
        val episodes = field("episodes")
        return Anime.placeholder(id, source).copy(
            title = title,
            originalTitle = string("title_orig") ?: title,
            posterUrl = sequenceOf("big", "medium", "small", "fullsize").mapNotNull { poster.string(it) }
                .map { if (it.startsWith("//")) "https:$it" else it }.firstOrNull { it.startsWith("https://") },
            kind = AnimeKind.from(field("type").string("alias")),
            status = AnimeStatus.from(field("anime_status").string("alias")),
            episodes = episodes.scalar("count")?.intOrNull?.coerceAtLeast(0) ?: 0,
            episodesAired = episodes.scalar("aired")?.intOrNull?.coerceAtLeast(0) ?: 0,
            score = field("rating").scalar("average")?.doubleOrNull,
            year = scalar("year")?.intOrNull?.takeIf { it > 0 },
        )
    }

    private fun JsonObject.field(name: String): JsonObject = this[name] as? JsonObject ?: JsonObject(emptyMap())
    private fun Map<String, JsonElement>.scalar(name: String): JsonPrimitive? = this[name] as? JsonPrimitive
    private fun JsonObject.string(name: String): String? = scalar(name)?.contentOrNull
}
