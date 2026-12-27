package pt.paulinoo.dbotkt.lyrics

import com.github.topi314.lavasrc.LavaSrcTools
import com.sedmelluq.discord.lavaplayer.tools.JsonBrowser
import com.sedmelluq.discord.lavaplayer.tools.io.HttpClientTools
import com.sedmelluq.discord.lavaplayer.track.AudioTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.http.client.config.RequestConfig
import org.apache.http.client.methods.HttpGet
import org.apache.http.client.utils.URIBuilder
import java.net.URI
import java.text.Normalizer
import kotlin.math.abs

/**
 * Finds lyrics on [LRCLIB](https://lrclib.net). Lookups throw [java.io.IOException] when the
 * service cannot be reached.
 */
class LrcLibClient : AutoCloseable {
    private val http =
        HttpClientTools.createCookielessThreadLocalManager().apply {
            configureRequests { config ->
                RequestConfig.copy(config)
                    .setConnectTimeout(TIMEOUT_MS)
                    .setSocketTimeout(TIMEOUT_MS)
                    .setConnectionRequestTimeout(TIMEOUT_MS)
                    .build()
            }
            configureBuilder { it.setUserAgent(USER_AGENT) }
        }

    /**
     * Searches by title and artist, which keeps the results tied to the right artist, and falls
     * back to a looser search by title alone when that finds nothing.
     */
    suspend fun findFor(track: AudioTrack): LyricsMatches {
        val title = cleanTitle(track.info.title.orEmpty()).ifEmpty { return LyricsMatches(emptyList(), null) }
        val artist = cleanArtist(track.info.author.orEmpty())

        val exact = if (artist.isEmpty()) emptyList() else search(title, artist)
        val results = exact.ifEmpty { search(simplify(title)) }
        return LyricsMatches(results, pickBest(results, track.duration.takeUnless { track.info.isStream }))
    }

    suspend fun search(query: String): List<Lyrics> = fetchList("q" to query)

    suspend fun search(
        trackName: String,
        artistName: String,
    ): List<Lyrics> = fetchList("track_name" to trackName, "artist_name" to artistName)

    /** Returns one version by its LRCLIB id, or null when it does not exist. */
    suspend fun getById(id: Long): Lyrics? = fetch(URI("${API}get/$id"))?.takeIf { it.isMap }?.toLyrics()

    override fun close() = http.close()

    private suspend fun fetchList(vararg parameters: Pair<String, String>): List<Lyrics> {
        val uri =
            URIBuilder("${API}search")
                .apply { parameters.forEach { (name, value) -> addParameter(name, value) } }
                .build()
        return fetch(uri)?.takeIf { it.isList }?.values().orEmpty().mapNotNull { it.toLyrics() }
    }

    private suspend fun fetch(uri: URI): JsonBrowser? =
        withContext(Dispatchers.IO) {
            http.`interface`.use { LavaSrcTools.fetchResponseAsJson(it, HttpGet(uri)) }
        }

    private fun JsonBrowser.toLyrics(): Lyrics? =
        Lyrics(
            id = get("id").asLong(0),
            trackName = get("trackName").text() ?: return null,
            artistName = get("artistName").text().orEmpty(),
            albumName = get("albumName").text(),
            durationSeconds = get("duration").text()?.toDoubleOrNull() ?: 0.0,
            instrumental = get("instrumental").asBoolean(false),
            plainLyrics = get("plainLyrics").text(),
            syncedLyrics = get("syncedLyrics").text(),
        )

    companion object {
        private const val API = "https://lrclib.net/api/"
        private const val TIMEOUT_MS = 10_000
        private const val USER_AGENT = "discord-music-bot"

        private val bracketed = Regex("""\s*(?:\([^)]*\)|\[[^]]*])""")
        private val channelNoise = Regex("""\s*-\s*Topic$|VEVO$|\s*-\s*Official.*$""", RegexOption.IGNORE_CASE)
        private val accents = Regex("""\p{M}""")
        private val symbols = Regex("""[^\p{L}\p{N} ]""")

        /** Prefers versions with text, then the closest duration, then synced lyrics. */
        internal fun pickBest(
            results: List<Lyrics>,
            durationMs: Long?,
        ): Lyrics? =
            results.filter { it.hasText && !it.instrumental }
                .ifEmpty { results }
                .minWithOrNull(
                    compareBy(
                        { if (durationMs == null) 0.0 else abs(it.durationSeconds - durationMs / 1000.0) },
                        { !it.hasSynced },
                    ),
                )

        /** Drops additions such as "(Official Video)" or "[HD]". */
        internal fun cleanTitle(title: String): String = title.replace(bracketed, "").trim()

        /** Drops YouTube channel naming, so "Queen - Topic" becomes "Queen". */
        internal fun cleanArtist(author: String): String = author.replace(channelNoise, "").trim()

        private fun simplify(text: String): String =
            Normalizer.normalize(text, Normalizer.Form.NFD)
                .replace(accents, "")
                .replace(symbols, "")
                .lowercase()
                .trim()
    }
}
