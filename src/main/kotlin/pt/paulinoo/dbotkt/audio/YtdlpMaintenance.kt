package pt.paulinoo.dbotkt.audio

import org.slf4j.LoggerFactory
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.time.LocalDate
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Keeps yt-dlp working: YouTube changes often, and releases only a few months old stop playing anything. */
internal class YtdlpMaintenance(private val path: String, private val autoUpdate: Boolean) {
    /** Checks yt-dlp now and then once a day. Runs in the background, so the bot does not wait for it. */
    fun start() {
        val scheduler = Executors.newSingleThreadScheduledExecutor { Thread(it, "yt-dlp-maintenance").apply { isDaemon = true } }
        scheduler.scheduleWithFixedDelay(::run, 0, 1, TimeUnit.DAYS)
    }

    fun run() {
        try {
            if (autoUpdate) update()
        } catch (e: Exception) {
            logger.warn("Could not update yt-dlp, keeping the installed version: {}", e.message)
        }
        try {
            val setup = YtdlpClient(path).setup()
            logger.info("yt-dlp {}, JavaScript runtime: {}", setup.version, setup.jsRuntime ?: "none")
            setup.problems(LocalDate.now()).forEach(logger::warn)
        } catch (e: Exception) {
            logger.warn("Could not run yt-dlp at {}, so the native source will be used: {}", path, e.message)
        }
    }

    /**
     * Updates a copy and swaps it in only once it has proved to run, so a bad download never replaces
     * a working program and tracks that are starting meanwhile are not disturbed.
     */
    private fun update() {
        val program = Path.of(path)
        if (!Files.isRegularFile(program)) throw IOException("YTDLP_PATH must be the full path of the program")
        val copy = program.resolveSibling("update-${program.fileName}")
        try {
            Files.copy(program, copy, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES)
            val candidate = YtdlpClient(copy.toString())
            val before = candidate.setup().version
            candidate.updateItself()
            val after = candidate.setup().version
            if (after == before) return
            Files.move(copy, program, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            logger.info("Updated yt-dlp from {} to {}", before, after)
        } finally {
            Files.deleteIfExists(copy)
        }
    }

    private companion object {
        val logger = LoggerFactory.getLogger(YtdlpMaintenance::class.java)
    }
}
