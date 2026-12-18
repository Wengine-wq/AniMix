package app.animix.data.downloads

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.File
import java.nio.ByteBuffer
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

private data class TrackFormat(val mime: String, val width: Int, val height: Int, val rate: Int, val channels: Int, val config: List<Int?>)

private fun MediaFormat.signature(): TrackFormat {
    fun number(key: String) = if (containsKey(key)) getInteger(key) else 0
    return TrackFormat(getString(MediaFormat.KEY_MIME).orEmpty(), number(MediaFormat.KEY_WIDTH), number(MediaFormat.KEY_HEIGHT),
        number(MediaFormat.KEY_SAMPLE_RATE), number(MediaFormat.KEY_CHANNEL_COUNT),
        (0..2).map { key -> if (containsKey("csd-$key")) getByteBuffer("csd-$key")?.duplicate()?.hashCode() else null })
}

/** Copy encoded samples directly. Unsupported playlists or changing tracks use the normal fallback. */
internal suspend fun remuxTransportStreams(playlist: File, output: File, progress: (Float) -> Unit): Boolean {
    val segments = tsSegments(playlist.readText()) ?: return false
    val total = segments.sumOf { it.durationUs }.coerceAtLeast(1)
    val formats = mutableMapOf<String, TrackFormat>()
    val tracks = mutableMapOf<String, Int>()
    val lastTimes = mutableMapOf<String, Long>()
    val buffer = ByteBuffer.allocateDirect(8 * 1024 * 1024)
    val info = MediaCodec.BufferInfo()
    val muxer = MediaMuxer(output.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    var started = false
    var base = 0L
    try {
        for ((index, segment) in segments.withIndex()) {
            currentCoroutineContext().ensureActive()
            val extractor = MediaExtractor()
            try {
                extractor.setDataSource(File(playlist.parentFile, segment.file).absolutePath)
                val selected = mutableMapOf<Int, String>()
                for (i in 0 until extractor.trackCount) {
                    val format = extractor.getTrackFormat(i)
                    val signature = format.signature()
                    val kind = when {
                        signature.mime.startsWith("video/") -> "video"
                        signature.mime.startsWith("audio/") -> "audio"
                        else -> continue
                    }
                    check(kind !in selected.values)
                    if (index == 0) {
                        formats[kind] = signature
                        tracks[kind] = muxer.addTrack(format)
                    } else check(formats[kind] == signature)
                    selected[i] = kind
                    extractor.selectTrack(i)
                }
                check(selected.isNotEmpty() && selected.size == tracks.size)
                if (!started) { muxer.start(); started = true }
                val first = extractor.sampleTime
                check(first >= 0)
                // HLS segment timestamps may reset. Keep the tracks in a common timeline.
                val offset = maxOf(base, (lastTimes.values.maxOrNull() ?: -1L) + 1)
                var samples = 0
                val sampled = mutableSetOf<String>()
                while (extractor.sampleTrackIndex >= 0) {
                    if (samples++ % 256 == 0) currentCoroutineContext().ensureActive()
                    val kind = selected.getValue(extractor.sampleTrackIndex)
                    sampled += kind
                    check(extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_ENCRYPTED == 0)
                    val time = offset + extractor.sampleTime - first
                    check(time >= 0 && time > (lastTimes[kind] ?: -1L))
                    buffer.clear()
                    val size = extractor.readSampleData(buffer, 0)
                    check(size in 1..buffer.capacity())
                    info.set(0, size, time, if (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                    muxer.writeSampleData(tracks.getValue(kind), buffer, info)
                    lastTimes[kind] = time
                    if (!extractor.advance()) break
                }
                check(samples > 0 && sampled.size == selected.size)
            } finally { extractor.release() }
            base += segment.durationUs
            progress((base.toFloat() / total).coerceIn(0f, 0.99f))
        }
        check(lastTimes.size == tracks.size)
        muxer.stop()
        started = false
        return output.length() > 0
    } finally {
        if (started) runCatching { muxer.stop() }
        muxer.release()
    }
}
