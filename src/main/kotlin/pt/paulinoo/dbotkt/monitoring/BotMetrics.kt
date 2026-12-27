package pt.paulinoo.dbotkt.monitoring

import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicLongArray

/** What delivered the audio of a YouTube track. More retries and native plays mean yt-dlp needs an update. */
enum class YoutubeBackend(val label: String) {
    YTDLP("yt-dlp"),
    YTDLP_RETRY("retry"),
    NATIVE("native"),
}

/** Cumulative, in-memory counters since the process started. */
class BotMetrics {
    private val tracksPlayed = AtomicLong()
    private val commandsExecuted = AtomicLong()
    private val errors = AtomicLong()
    private val youtubePlays = AtomicLongArray(YoutubeBackend.entries.size)

    fun trackPlayed() {
        tracksPlayed.incrementAndGet()
    }

    fun commandExecuted() {
        commandsExecuted.incrementAndGet()
    }

    fun errorOccurred() {
        errors.incrementAndGet()
    }

    fun youtubePlayed(backend: YoutubeBackend) {
        youtubePlays.incrementAndGet(backend.ordinal)
    }

    fun snapshot() =
        MetricsSnapshot(
            tracksPlayed = tracksPlayed.get(),
            commandsExecuted = commandsExecuted.get(),
            errors = errors.get(),
            youtubePlays = YoutubeBackend.entries.associateWith { youtubePlays.get(it.ordinal) },
        )
}

data class MetricsSnapshot(
    val tracksPlayed: Long,
    val commandsExecuted: Long,
    val errors: Long,
    val youtubePlays: Map<YoutubeBackend, Long>,
)
