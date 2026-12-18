package app.animix.data.downloads

internal data class TsSegment(val file: String, val durationUs: Long)

/** Only simple, locally rewritten transport streams can be remuxed without decoding. */
internal fun tsSegments(playlist: String): List<TsSegment>? {
    val result = mutableListOf<TsSegment>()
    var duration: Long? = null
    for (raw in playlist.lineSequence()) {
        val line = raw.trim()
        when {
            line.startsWith("#EXT-X-KEY") || line.startsWith("#EXT-X-MAP") || line.startsWith("#EXT-X-BYTERANGE") ||
                line.startsWith("#EXT-X-DISCONTINUITY") || line.startsWith("#EXT-X-STREAM-INF") -> return null
            line.startsWith("#EXTINF:") -> {
                val seconds = line.substringAfter(':').substringBefore(',').toDoubleOrNull() ?: return null
                if (!seconds.isFinite() || seconds <= 0 || seconds > 3600) return null
                duration = (seconds * 1_000_000).toLong()
            }
            line.isNotEmpty() && !line.startsWith('#') -> {
                if (!line.matches(Regex("resource-[0-9]{6}\\.ts", RegexOption.IGNORE_CASE))) return null
                result += TsSegment(line, duration ?: return null)
                duration = null
            }
        }
    }
    return result.takeIf { it.isNotEmpty() && duration == null }
}
