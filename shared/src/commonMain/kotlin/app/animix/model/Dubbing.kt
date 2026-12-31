package app.animix.model

import kotlinx.serialization.Serializable

/** A time range to skip, with optional sub-second timings from the episode's provider. */
@Serializable
data class SkipRange(val start: Int, val length: Int, val preciseStartMs: Long? = null, val preciseEndMs: Long? = null) {
    val end: Int get() = start + length
    val startMs: Long get() = preciseStartMs ?: start * 1000L
    val endMs: Long get() = preciseEndMs ?: (start.toLong() + length) * 1000L
}

@Serializable
data class Episode(
    val number: String,
    val videoId: Long?,
    val iframeUrl: String,
    val durationSeconds: Int?,
    val opening: SkipRange?,
    val ending: SkipRange?,
) {
    val sortKey: Double get() = number.toDoubleOrNull() ?: Double.MAX_VALUE
}

/** One dubbing studio served by one player, with its episodes in order. */
@Serializable
data class Dubbing(
    val studio: String,
    val player: String,
    val episodes: List<Episode>,
) {
    val isKodik: Boolean get() = player.contains("kodik", ignoreCase = true)
    val key: String get() = "${player.lowercase()}|${studio.lowercase()}"
}

/** Find an in-app option for the same episode without changing the episode number. */
internal fun List<Dubbing>.playableAlternativeFor(selected: Dubbing?, episode: Episode?): Dubbing? {
    if (selected == null || selected.isKodik || episode == null) return null
    return firstOrNull { it.isKodik && it.episodes.any { candidate -> candidate.number == episode.number } }
}

/** Where an anime can be watched, resolved from YummyAnime. */
@Serializable
data class WatchSource(
    val yummyId: Int,
    val title: String,
    val dubbings: List<Dubbing>,
)
