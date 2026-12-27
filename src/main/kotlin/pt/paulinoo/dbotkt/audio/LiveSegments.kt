package pt.paulinoo.dbotkt.audio

import com.sedmelluq.discord.lavaplayer.tools.io.HttpClientTools
import com.sedmelluq.discord.lavaplayer.tools.io.HttpInterface
import org.apache.http.client.config.RequestConfig
import org.apache.http.client.methods.HttpGet
import org.slf4j.LoggerFactory
import java.io.IOException
import java.io.InputStream
import java.net.URI
import java.time.Duration

/**
 * The audio of a live stream, which YouTube publishes as a playlist of short files that keeps growing.
 *
 * Links stop working after some hours, so [renewPlaylist] is asked for a new one whenever that happens.
 */
internal class LiveSegments(
    private val http: HttpInterface,
    private var playlist: URI,
    private val pollInterval: Duration = Duration.ofSeconds(2),
    private val maxSilence: Duration = Duration.ofSeconds(30),
    private val renewPlaylist: () -> URI?,
) {
    private val waiting = ArrayDeque<String>()
    private var last: String? = null
    private var ended = false

    init {
        http.context.requestConfig =
            RequestConfig.custom()
                .setConnectTimeout(TIMEOUT_MS)
                .setSocketTimeout(TIMEOUT_MS)
                .setConnectionRequestTimeout(TIMEOUT_MS)
                .build()
    }

    /** Reads the playlist. Returns false when it cannot be used. */
    fun refresh(): Boolean {
        val lines =
            attempt("playlist") { HttpClientTools.fetchResponseLines(http, HttpGet(playlist), "live playlist") }
                ?: return false
        val segments = lines.filter { it.isNotBlank() && !it.startsWith("#") }.map { playlist.resolve(it).toString() }
        val fresh = after(last, segments)
        waiting += fresh
        fresh.lastOrNull()?.let { last = it }
        ended = "#EXT-X-ENDLIST" in lines
        return true
    }

    /** Opens the next piece, waiting for it to be published. Returns null once the stream is over. */
    fun next(): InputStream? {
        val giveUpAt = System.nanoTime() + maxSilence.toNanos()
        while (true) {
            waiting.removeFirstOrNull()?.let { segment ->
                attempt("segment") { open(segment) }?.let { return it }
                // The links have expired or fell behind: continue with what is live now.
                waiting.clear()
            }
            if (ended || System.nanoTime() > giveUpAt) return null
            if (!refresh()) renewPlaylist()?.let { playlist = it }
            if (waiting.isEmpty()) Thread.sleep(pollInterval)
        }
    }

    private fun open(segment: String): InputStream {
        val response = http.execute(HttpGet(segment))
        val status = response.statusLine.statusCode
        if (!HttpClientTools.isSuccessWithContent(status)) {
            response.close()
            throw IOException("status $status")
        }
        return response.entity.content
    }

    private fun <T : Any> attempt(
        part: String,
        request: () -> T,
    ): T? =
        try {
            request()
        } catch (e: IOException) {
            // Stopping a track interrupts it, which must not look like a bad link.
            if (Thread.currentThread().isInterrupted) throw e
            logger.debug("Could not read a live {}: {}", part, e.message)
            null
        }

    companion object {
        private val logger = LoggerFactory.getLogger(LiveSegments::class.java)
        private const val TIMEOUT_MS = 10_000

        // The playlist reaches back an hour. Three pieces from its end is what the HLS standard recommends.
        private const val DISTANCE_FROM_LIVE = 3
        private val SEQUENCE = Regex("""/sq/(\d+)/""")

        /** The [segments] that follow [last], or the most recent ones when it is not among them. */
        internal fun after(
            last: String?,
            segments: List<String>,
        ): List<String> {
            val position = if (last == null) -1 else segments.indexOfLast { identity(it) == identity(last) }
            return if (position < 0) segments.takeLast(DISTANCE_FROM_LIVE) else segments.drop(position + 1)
        }

        /** The number of a segment stays the same when a renewed playlist links to it differently. */
        private fun identity(segment: String): String = SEQUENCE.find(segment)?.groupValues?.get(1) ?: segment
    }
}
