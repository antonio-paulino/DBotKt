package pt.paulinoo.dbotkt.audio

import com.sedmelluq.discord.lavaplayer.tools.JsonBrowser
import com.sedmelluq.discord.lavaplayer.tools.Units
import org.slf4j.LoggerFactory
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

    fun findStream(
        videoUrl: String,
        mode: Mode,
    ): YtdlpStream = parse(run(PLAYBACK_ARGUMENTS + mode.arguments + videoUrl, mode.timeoutSeconds))

    /** Logs the installed versions and anything about them that is likely to break playback. */
    fun checkSetup() {
        try {
            // Without a link yt-dlp describes itself and then exits with an error.
            val output = run(listOf("-v"), timeoutSeconds = 20, mayFail = true)
            val setup = YtdlpSetup.parse(output) ?: throw IOException("unexpected answer: ${output.trim().takeLast(MAX_ERROR_LENGTH)}")
            logger.info("yt-dlp {}, JavaScript runtime: {}", setup.version, setup.jsRuntime ?: "none")
            setup.problems(LocalDate.now()).forEach(logger::warn)
        } catch (e: IOException) {
            logger.warn("Could not run yt-dlp at {}, so the native source will be used: {}", path, e.message)
        }
    }

    private fun run(
        arguments: List<String>,
        timeoutSeconds: Long,
        mayFail: Boolean = false,
    ): String {
        val process = ProcessBuilder(listOf(path) + arguments).redirectErrorStream(true).start()
        // Reading the output below only ends with the process, so a hung one has to be killed from outside.
        CompletableFuture.delayedExecutor(timeoutSeconds, TimeUnit.SECONDS).execute { process.destroyForcibly() }
        val output = process.inputStream.bufferedReader().use { it.readText() }
        val exitCode = process.waitFor()
        if (exitCode != 0 && !mayFail) throw IOException("yt-dlp failed with code $exitCode: ${output.trim().takeLast(MAX_ERROR_LENGTH)}")
        return output
    }

    companion object {
        private val logger = LoggerFactory.getLogger(YtdlpClient::class.java)
        private const val MAX_ERROR_LENGTH = 300

        // Only plain HTTPS files: the player cannot read segmented streams.
        private val PLAYBACK_ARGUMENTS =
            listOf("-q", "--no-warnings", "--no-playlist", "--socket-timeout", "10", "-f", "bestaudio[protocol=https]", "-J")

        fun parse(output: String): YtdlpStream {
            val json = JsonBrowser.parse(output)
            val url = json.get("url").text() ?: throw IOException("yt-dlp returned no audio link")
            return YtdlpStream(
                url = URI(url),
                isWebm = json.get("ext").text() == "webm",
                contentLength = json.get("filesize").asLong(Units.CONTENT_LENGTH_UNKNOWN),
                availableAt = json.get("available_at").asLong(0).takeIf { it > 0 }?.let(Instant::ofEpochSecond),
            )
        }
    }
}
