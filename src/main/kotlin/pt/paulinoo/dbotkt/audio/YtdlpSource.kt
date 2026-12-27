package pt.paulinoo.dbotkt.audio

import com.github.topi314.lavasrc.ytdlp.YoutubePersistentHttpStream
import com.github.topi314.lavasrc.ytdlp.YtdlpAudioSourceManager
import com.github.topi314.lavasrc.ytdlp.YtdlpAudioTrack
import com.sedmelluq.discord.lavaplayer.container.adts.AdtsAudioTrack
import com.sedmelluq.discord.lavaplayer.container.matroska.MatroskaAudioTrack
import com.sedmelluq.discord.lavaplayer.container.mpeg.MpegAudioTrack
import com.sedmelluq.discord.lavaplayer.player.AudioPlayerManager
import com.sedmelluq.discord.lavaplayer.tools.JsonBrowser
import com.sedmelluq.discord.lavaplayer.tools.io.ChainedInputStream
import com.sedmelluq.discord.lavaplayer.track.AudioItem
import com.sedmelluq.discord.lavaplayer.track.AudioPlaylist
import com.sedmelluq.discord.lavaplayer.track.AudioReference
import com.sedmelluq.discord.lavaplayer.track.AudioTrack
import com.sedmelluq.discord.lavaplayer.track.AudioTrackInfo
import com.sedmelluq.discord.lavaplayer.track.BasicAudioPlaylist
import com.sedmelluq.discord.lavaplayer.track.InternalAudioTrack
import com.sedmelluq.discord.lavaplayer.track.playback.LocalAudioTrackExecutor
import org.slf4j.LoggerFactory
import pt.paulinoo.dbotkt.monitoring.BotMetrics
import pt.paulinoo.dbotkt.monitoring.YoutubeBackend
import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicReference

/**
 * YouTube through yt-dlp. LavaSrc's own version gives up on the first link YouTube refuses; this one
 * asks for another, and hands what yt-dlp cannot find or play over to the native source.
 */
internal class YtdlpSource(
    path: String,
    val metrics: BotMetrics,
    private val loadNatively: (AudioReference) -> AudioItem?,
) : YtdlpAudioSourceManager(path) {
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

    override fun getItem(identifier: String): AudioItem? {
        val limit =
            when {
                // Mixes never end.
                "list=RD" in identifier -> mixPlaylistLoadLimit
                "list=" in identifier -> playlistLoadLimit
                else -> null
            }
        val json = client.lookUp(identifier, limit)
        return when (json.get("_type").text()) {
            "playlist" -> selectLinkedVideo(parsePlaylist(json), identifier)
            "video" -> parseVideo(json.apply { put("url", get("webpage_url").text()) })
            else -> null
        }
    }

    override fun parseVideo(json: JsonBrowser): AudioTrack {
        val info = super.parseVideo(json).info
        // Search results and playlists only say it this way.
        val isLive = info.isStream || json.get("live_status").text() == "is_live"
        return YtdlpTrack(
            AudioTrackInfo(info.title, info.author, info.length, info.identifier, isLive, info.uri, info.artworkUrl, info.isrc),
            this,
        )
    }

    /** A link to one video of a playlist asks for that video first. */
    internal fun selectLinkedVideo(
        item: AudioItem,
        link: String,
    ): AudioItem {
        val videoId = LINKED_VIDEO.find(link)?.groupValues?.get(1) ?: return item
        val playlist = item as? AudioPlaylist ?: return item
        val selected = playlist.tracks.firstOrNull { it.identifier == videoId } ?: return item
        return BasicAudioPlaylist(playlist.name, playlist.tracks, selected, false)
    }

    fun nativeTrack(videoId: String): InternalAudioTrack? =
        loadNatively(AudioReference("https://www.youtube.com/watch?v=$videoId", null)) as? InternalAudioTrack

    private companion object {
        val logger = LoggerFactory.getLogger(YtdlpSource::class.java)
        val LINKED_VIDEO = Regex("""(?:[?&]v=|youtu\.be/)([\w-]{11})""")
    }
}

internal class YtdlpTrack(
    info: AudioTrackInfo,
    private val source: YtdlpSource,
    /** A link that worked before, for a repeated track. It is checked again, as links expire after some hours. */
    @Volatile private var knownLink: Link? = null,
) : YtdlpAudioTrack(info, source) {
    class Link(val stream: YtdlpStream, val mode: YtdlpClient.Mode)

    private val preparation = AtomicReference<Preparation<Link?>>()

    /** Finds a working link in the background, so that playback can start at once. */
    fun prepare(executor: Executor) {
        if (trackInfo.isStream || knownLink != null) return
        val work = Preparation(::findWorkingLink)
        if (preparation.compareAndSet(null, work)) executor.execute(work::start)
    }

    override fun process(executor: LocalAudioTrackExecutor) {
        if (if (trackInfo.isStream) playLive(executor) else playThroughYtdlp(executor)) return

        logger.warn("yt-dlp could not play '{}', using the native source", trackInfo.title)
        val track = source.nativeTrack(trackInfo.identifier) ?: throw IOException("No YouTube source could play this track")
        source.metrics.youtubePlayed(YoutubeBackend.NATIVE)
        processDelegate(track, executor)
    }

    private fun playThroughYtdlp(executor: LocalAudioTrackExecutor): Boolean {
        knownLink?.let { if (play(it, executor)) return true }
        preparation.get()?.let { work ->
            // Without a link both modes failed just now, so trying them again would only add silence.
            val prepared = work.await() ?: return false
            if (play(prepared, executor)) return true
        }
        return YtdlpClient.Mode.entries.any { mode -> findLink(mode)?.let { play(it, executor) } ?: false }
    }

    private fun playLive(executor: LocalAudioTrackExecutor): Boolean =
        source.httpInterface.use { http ->
            YtdlpClient.Mode.entries.any { mode ->
                val link = findLink(mode) ?: return@any false
                val segments =
                    LiveSegments(http, link.stream.url) { YtdlpClient.Mode.entries.firstNotNullOfOrNull(::findLink)?.stream?.url }
                if (!segments.refresh()) return@any false

                logger.info("Got the live audio of '{}' from yt-dlp ({})", trackInfo.title, mode)
                source.metrics.youtubePlayed(mode.backend)
                ChainedInputStream(segments::next).use { processDelegate(AdtsAudioTrack(trackInfo, it), executor) }
                true
            }
        }

    private fun findWorkingLink(): Link? =
        YtdlpClient.Mode.entries.firstNotNullOfOrNull { mode ->
            findLink(mode)?.takeIf { link -> open(link) { true } ?: false }
        }

    /** Returns once the link can be used, or null when yt-dlp has none. */
    private fun findLink(mode: YtdlpClient.Mode): Link? =
        try {
            source.client.findStream(trackInfo.uri, mode, trackInfo.isStream).let { stream ->
                waitUntil(stream.availableAt)
                Link(stream, mode)
            }
        } catch (e: IOException) {
            logger.warn("yt-dlp ({}) found no audio for '{}': {}", mode, trackInfo.title, e.message)
            null
        }

    /** Returns false when the link does not work. Failures after that point are thrown instead. */
    private fun play(
        link: Link,
        executor: LocalAudioTrackExecutor,
    ): Boolean =
        open(link) { input ->
            logger.info("Got the audio of '{}' from yt-dlp ({})", trackInfo.title, link.mode)
            source.metrics.youtubePlayed(link.mode.backend)
            knownLink = link
            val track = if (link.stream.isWebm) MatroskaAudioTrack(trackInfo, input) else MpegAudioTrack(trackInfo, input)
            processDelegate(track, executor)
            true
        } ?: false

    /** Connects to [link] and runs [use], or returns null when that does not work. */
    private fun <T : Any> open(
        link: Link,
        use: (YoutubePersistentHttpStream) -> T,
    ): T? =
        source.httpInterface.use { http ->
            YoutubePersistentHttpStream(http, link.stream.url, link.stream.contentLength).use { input ->
                val status =
                    try {
                        input.checkStatusCode()
                    } catch (e: IOException) {
                        // Stopping a track interrupts it, which must not look like a bad link.
                        if (Thread.currentThread().isInterrupted) throw e
                        logger.warn("Could not reach the yt-dlp ({}) link of '{}': {}", link.mode, trackInfo.title, e.toString())
                        return null
                    }
                if (status in HTTP_SUCCESS) {
                    use(input)
                } else {
                    logger.info("YouTube refused the yt-dlp ({}) link of '{}' with status {}", link.mode, trackInfo.title, status)
                    null
                }
            }
        }

    override fun makeShallowClone(): AudioTrack = YtdlpTrack(trackInfo, source, knownLink)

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
