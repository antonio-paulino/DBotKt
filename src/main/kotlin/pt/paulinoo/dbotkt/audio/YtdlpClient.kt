package pt.paulinoo.dbotkt.audio

import com.sedmelluq.discord.lavaplayer.tools.JsonBrowser
import com.sedmelluq.discord.lavaplayer.tools.Units
import pt.paulinoo.dbotkt.monitoring.YoutubeBackend
import java.io.IOException
import java.net.URI
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

/** An audio file yt-dlp found. YouTube refuses requests for it made before [availableAt]. */
internal data class YtdlpStream(
    val url: URI,
    val isWebm: Boolean,
    val contentLength: Long,
    val availableAt: Instant?,
)

/** The installed yt-dlp, as it describes itself. */
internal data class YtdlpSetup(val version: String, val jsRuntime: String?) {
    /** What is likely to make YouTube refuse its links. */
    fun problems(today: LocalDate): List<String> =
        buildList {
            val age = releaseDate()?.let { ChronoUnit.DAYS.between(it, today) }
            if (age != null && age > MAX_AGE_DAYS) add("yt-dlp $version is $age days old, so YouTube may refuse its links: update it")
            if (jsRuntime == null) add("yt-dlp found no JavaScript runtime, so refused links cannot be retried properly: install Deno")
        }

    /** Versions are release dates, such as 2026.12.12. */
    private fun releaseDate(): LocalDate? {
        val (year, month, day) = version.split('.').mapNotNull(String::toIntOrNull).takeIf { it.size >= 3 } ?: return null
        return try {
            LocalDate.of(year, month, day)
        } catch (_: DateTimeException) {
            null
        }
    }

    companion object {
        private const val MAX_AGE_DAYS = 90
        private val VERSION = Regex("""yt-dlp version (?:\S+@)?([\d.]+)""")
        private val JS_RUNTIME = Regex("""JS runtimes: (\S.*)""")

        /** Reads the output of `yt-dlp -v`. */
        fun parse(output: String): YtdlpSetup? {
            val version = VERSION.find(output)?.groupValues?.get(1) ?: return null
            val runtime = JS_RUNTIME.find(output)?.groupValues?.get(1)?.trim()
            return YtdlpSetup(version, runtime?.takeUnless { it == "none" })
        }
    }
}

/** Asks the yt-dlp program for the audio of a video. */
internal class YtdlpClient(private val path: String) {
    enum class Mode(val arguments: List<String>, val timeoutSeconds: Long, val backend: YoutubeBackend) {
        /** Takes about half the time, but some of the links it gives are refused. */
        FAST(listOf("--no-js-runtimes"), timeoutSeconds = 10, YoutubeBackend.YTDLP),

        /** Solves YouTube's JavaScript challenges, which needs Deno installed. */
        FULL(emptyList(), timeoutSeconds = 20, YoutubeBackend.YTDLP_RETRY),
    }

    /** Finds the audio of a video, or the playlist of its audio segments when it [isLive]. */
    fun findStream(
        videoUrl: String,
        mode: Mode,
        isLive: Boolean = false,
    ): YtdlpStream {
        val format = if (isLive) LIVE_FORMAT else FILE_FORMAT
        return parse(run(PLAYBACK_ARGUMENTS + listOf("-f", format) + mode.arguments + videoUrl, mode.timeoutSeconds))
    }

    /** Describes a video, playlist or search, listing at most [limit] entries when one is given. */
    fun lookUp(
        identifier: String,
        limit: Int?,
    ): JsonBrowser {
        val items = if (limit == null) emptyList() else listOf("--playlist-items", "1:$limit")
        return readJson(run(LOOKUP_ARGUMENTS + items + identifier, LOOKUP_TIMEOUT_SECONDS))
    }

    /** Asks the program about itself, which fails when it cannot run at all. */
    fun setup(): YtdlpSetup {
        // Without a link yt-dlp describes itself and then exits with an error.
        val output = run(listOf("-v"), timeoutSeconds = 20, mayFail = true)
        return YtdlpSetup.parse(output) ?: throw IOException("unexpected answer: ${output.trim().takeLast(MAX_ERROR_LENGTH)}")
    }

    /** Has yt-dlp replace its own file with the latest stable release, which it verifies itself. */
    fun updateItself() {
        run(listOf("-U"), timeoutSeconds = 120)
    }

    private fun run(
        arguments: List<String>,
        timeoutSeconds: Long,
        mayFail: Boolean = false,
    ): String {
        val process = ProcessBuilder(listOf(path) + arguments).redirectErrorStream(true).start()
        // Reading the output below only ends with the process, so a hung one has to be killed from outside.
        CompletableFuture.delayedExecutor(timeoutSeconds, TimeUnit.SECONDS).execute {
            // Its JavaScript runtime is a process of its own, which would otherwise live on.
            process.descendants().forEach { it.destroyForcibly() }
            process.destroyForcibly()
        }
        val output = process.inputStream.bufferedReader().use { it.readText() }
        val exitCode = process.waitFor()
        if (exitCode != 0 && !mayFail) throw IOException("yt-dlp failed with code $exitCode: ${output.trim().takeLast(MAX_ERROR_LENGTH)}")
        return output
    }

    companion object {
        private const val MAX_ERROR_LENGTH = 300

        /** Long enough for a playlist of a thousand videos, and leaves time to ask the native source. */
        private const val LOOKUP_TIMEOUT_SECONDS = 60L

        // Only plain HTTPS files: the player cannot read other segmented streams.
        private const val FILE_FORMAT = "bestaudio[protocol=https]"
        private const val LIVE_FORMAT = "bestaudio[protocol=m3u8_native]"
        private val PLAYBACK_ARGUMENTS = listOf("-q", "--no-warnings", "--no-playlist", "--socket-timeout", "10", "-J")

        // Titles and lengths need neither the JavaScript challenges nor a playable format.
        private val LOOKUP_ARGUMENTS =
            listOf(
                "-q",
                "--no-warnings",
                "--flat-playlist",
                "--skip-download",
                "--ignore-no-formats-error",
                "--no-js-runtimes",
                "--socket-timeout",
                "10",
                "-J",
            )

        fun parse(output: String): YtdlpStream {
            val json = readJson(output)
            val url = json.get("url").text() ?: throw IOException("yt-dlp returned no audio link")
            return YtdlpStream(
                url = URI(url),
                isWebm = json.get("ext").text() == "webm",
                contentLength = json.get("filesize").asLong(Units.CONTENT_LENGTH_UNKNOWN),
                availableAt = json.get("available_at").asLong(0).takeIf { it > 0 }?.let(Instant::ofEpochSecond),
            )
        }

        /** The answer is one line, which notices such as deprecations may precede. */
        private fun readJson(output: String): JsonBrowser {
            val answer = output.lineSequence().lastOrNull { it.startsWith("{") }
            return JsonBrowser.parse(answer ?: throw IOException("yt-dlp gave no answer: ${output.trim().takeLast(MAX_ERROR_LENGTH)}"))
        }
    }
}
