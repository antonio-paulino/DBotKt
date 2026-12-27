package pt.paulinoo.dbotkt.audio

import com.github.topi314.lavasrc.ytdlp.YoutubePersistentHttpStream
import com.github.topi314.lavasrc.ytdlp.YtdlpAudioSourceManager
import com.github.topi314.lavasrc.ytdlp.YtdlpAudioTrack
import com.sedmelluq.discord.lavaplayer.container.matroska.MatroskaAudioTrack
import com.sedmelluq.discord.lavaplayer.container.mpeg.MpegAudioTrack
import com.sedmelluq.discord.lavaplayer.player.AudioPlayerManager
import com.sedmelluq.discord.lavaplayer.tools.JsonBrowser
import com.sedmelluq.discord.lavaplayer.track.AudioItem
import com.sedmelluq.discord.lavaplayer.track.AudioReference
import com.sedmelluq.discord.lavaplayer.track.AudioTrack
import com.sedmelluq.discord.lavaplayer.track.AudioTrackInfo
import com.sedmelluq.discord.lavaplayer.track.InternalAudioTrack
import com.sedmelluq.discord.lavaplayer.track.playback.LocalAudioTrackExecutor
import org.slf4j.LoggerFactory
import pt.paulinoo.dbotkt.monitoring.BotMetrics
import pt.paulinoo.dbotkt.monitoring.YoutubeBackend
import java.io.IOException
import java.time.Duration
import java.time.Instant

/**
 * YouTube through yt-dlp. LavaSrc's own version gives up on the first link YouTube refuses; this one
 * asks for another, and hands what yt-dlp cannot find or play over to the native source.
 */
internal class YtdlpSource(
    path: String,
    val metrics: BotMetrics,
    private val loadNatively: (AudioReference) -> AudioItem?,
) : YtdlpAudioSourceManager(path, 0, LOOKUP_ARGUMENTS, null) {
    val client = YtdlpClient(path)

    /** Returning null makes Lavaplayer ask the next source, which is the native one. */
    override fun loadItem(
        manager: AudioPlayerManager,
        reference: AudioReference,
    ): AudioItem? =
        try {
            super.loadItem(manager, reference)
        } catch (e: RuntimeException) {
            if (Thread.currentThread().isInterrupted) throw e
            logger.warn("yt-dlp could not look up '{}', trying the native source: {}", reference.identifier, e.message)
            null
        }

    override fun parseVideo(json: JsonBrowser): AudioTrack = YtdlpTrack(super.parseVideo(json).info, this)

    fun nativeTrack(videoId: String): InternalAudioTrack? =
        loadNatively(AudioReference("https://www.youtube.com/watch?v=$videoId", null)) as? InternalAudioTrack

    private companion object {
        val logger = LoggerFactory.getLogger(YtdlpSource::class.java)

        // Titles and lengths need neither the JavaScript challenges nor a playable format.
        val LOOKUP_ARGUMENTS =
            arrayOf(
                "-q",
                "--no-warnings",
                "--flat-playlist",
                "--skip-download",
                "--ignore-no-formats-error",
                "--no-js-runtimes",
                "-J",
            )
    }
}

internal class YtdlpTrack(info: AudioTrackInfo, private val source: YtdlpSource) : YtdlpAudioTrack(info, source) {
    override fun process(executor: LocalAudioTrackExecutor) {
        if (trackInfo.isStream) return super.process(executor)
        if (YtdlpClient.Mode.entries.any { playThroughYtdlp(it, executor) }) return

        logger.warn("yt-dlp could not play '{}', using the native source", trackInfo.title)
        val track = source.nativeTrack(trackInfo.identifier) ?: throw IOException("No YouTube source could play this track")
        source.metrics.youtubePlayed(YoutubeBackend.NATIVE)
        processDelegate(track, executor)
    }

    /** Returns false when no audio could be obtained. Failures after that point are thrown instead. */
    private fun playThroughYtdlp(
        mode: YtdlpClient.Mode,
        executor: LocalAudioTrackExecutor,
    ): Boolean {
        source.httpInterface.use { http ->
            val stream =
                try {
                    source.client.findStream(trackInfo.uri, mode)
                } catch (e: IOException) {
                    logger.warn("yt-dlp ({}) found no audio for '{}': {}", mode, trackInfo.title, e.message)
                    return false
                }
            waitUntil(stream.availableAt)

            YoutubePersistentHttpStream(http, stream.url, stream.contentLength).use { input ->
                val status = input.checkStatusCode()
                if (status !in HTTP_SUCCESS) {
                    logger.info("YouTube refused the yt-dlp ({}) link of '{}' with status {}", mode, trackInfo.title, status)
                    return false
                }
                logger.info("Got the audio of '{}' from yt-dlp ({})", trackInfo.title, mode)
                source.metrics.youtubePlayed(mode.backend)
                val track = if (stream.isWebm) MatroskaAudioTrack(trackInfo, input) else MpegAudioTrack(trackInfo, input)
                processDelegate(track, executor)
                return true
            }
        }
    }

    override fun makeShallowClone(): AudioTrack = YtdlpTrack(trackInfo, source)

    private fun waitUntil(availableAt: Instant?) {
        val wait = Duration.between(Instant.now(), availableAt ?: return)
        if (wait.isPositive) Thread.sleep(minOf(wait, MAX_WAIT))
    }

    private companion object {
        val logger = LoggerFactory.getLogger(YtdlpTrack::class.java)
        val HTTP_SUCCESS = 200..299
        val MAX_WAIT: Duration = Duration.ofSeconds(10)
    }
}
