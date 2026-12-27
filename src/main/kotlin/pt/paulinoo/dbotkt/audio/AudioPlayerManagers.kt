package pt.paulinoo.dbotkt.audio

import com.github.topi314.lavasrc.mirror.DefaultMirroringAudioTrackResolver
import com.github.topi314.lavasrc.spotify.SpotifySourceManager
import com.sedmelluq.discord.lavaplayer.format.StandardAudioDataFormats
import com.sedmelluq.discord.lavaplayer.player.AudioConfiguration
import com.sedmelluq.discord.lavaplayer.player.AudioPlayerManager
import com.sedmelluq.discord.lavaplayer.player.DefaultAudioPlayerManager
import dev.lavalink.youtube.YoutubeAudioSourceManager
import dev.lavalink.youtube.YoutubeSourceOptions
import dev.lavalink.youtube.clients.AndroidVr
import dev.lavalink.youtube.clients.ClientOptions
import dev.lavalink.youtube.clients.MWeb
import dev.lavalink.youtube.clients.Music
import dev.lavalink.youtube.clients.Tv
import dev.lavalink.youtube.clients.TvHtml5Simply
import dev.lavalink.youtube.clients.Web
import org.slf4j.LoggerFactory
import pt.paulinoo.dbotkt.config.SpotifyConfig
import pt.paulinoo.dbotkt.config.YoutubeConfig
import pt.paulinoo.dbotkt.monitoring.BotMetrics
import java.util.concurrent.CompletableFuture

/** Builds the Lavaplayer manager: which sources it can load from and the output quality. */
object AudioPlayerManagers {
    private val logger = LoggerFactory.getLogger(AudioPlayerManagers::class.java)

    // Slow starts are normal: the stream is resolved only at playback, and yt-dlp may use up both its
    // attempts (30 s) before the native source gets its turn.
    private const val STUCK_THRESHOLD_MS = 45_000L
    private const val MAX_OPUS_QUALITY = 10

    fun create(
        spotify: SpotifyConfig,
        youtube: YoutubeConfig,
        metrics: BotMetrics,
    ): AudioPlayerManager =
        DefaultAudioPlayerManager().apply {
            configuration.resamplingQuality = AudioConfiguration.ResamplingQuality.HIGH
            configuration.opusEncodingQuality = MAX_OPUS_QUALITY
            configuration.outputFormat = StandardAudioDataFormats.DISCORD_OPUS
            setTrackStuckThreshold(STUCK_THRESHOLD_MS)

            registerSourceManager(spotifySource(spotify))
            // yt-dlp and the native source both handle YouTube links and "ytsearch:"; the first one
            // registered is asked first.
            val native = youtubeSource(youtube)
            youtube.ytdlpPath?.let { path ->
                registerSourceManager(YtdlpSource(path, metrics) { native.loadItem(this, it) })
                // In the background: it takes a few seconds and the bot can start without the answer.
                CompletableFuture.runAsync { YtdlpClient(path).checkSetup() }
                logger.info("yt-dlp source enabled ({}); the native YouTube source stays as fallback", path)
            }
            registerSourceManager(native)
        }

    private fun DefaultAudioPlayerManager.spotifySource(config: SpotifyConfig) =
        SpotifySourceManager(
            config.clientId,
            config.clientSecret,
            config.market,
            this,
            DefaultMirroringAudioTrackResolver(null),
        )

    private fun youtubeSource(config: YoutubeConfig): YoutubeAudioSourceManager {
        val options = YoutubeSourceOptions()
        config.cipher?.let { options.setRemoteCipher(it.url, it.password, null) }
        logger.info("YouTube remote cipher {}", if (config.cipher != null) "enabled" else "not configured")

        val searchOnly =
            ClientOptions().apply {
                videoLoading = false
                playback = false
                playlistLoading = false
                searching = true
            }
        val source =
            YoutubeAudioSourceManager(
                options,
                Tv(),
                TvHtml5Simply(),
                AndroidVr(),
                Web(),
                MWeb(),
                Music(searchOnly),
            )
        config.refreshToken?.let {
            source.useOauth2(it, true)
            logger.info("YouTube OAuth2 enabled")
        }
        return source
    }
}
