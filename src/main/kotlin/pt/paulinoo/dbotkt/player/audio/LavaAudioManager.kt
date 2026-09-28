package pt.paulinoo.dbotkt.player.audio

import com.github.topi314.lavasrc.mirror.DefaultMirroringAudioTrackResolver
import com.github.topi314.lavasrc.spotify.SpotifySourceManager
import com.github.topi314.lavasrc.ytdlp.YtdlpAudioSourceManager
import com.sedmelluq.discord.lavaplayer.format.StandardAudioDataFormats
import com.sedmelluq.discord.lavaplayer.player.AudioConfiguration
import com.sedmelluq.discord.lavaplayer.player.AudioLoadResultHandler
import com.sedmelluq.discord.lavaplayer.player.DefaultAudioPlayerManager
import com.sedmelluq.discord.lavaplayer.source.AudioSourceManagers
import com.sedmelluq.discord.lavaplayer.tools.FriendlyException
import com.sedmelluq.discord.lavaplayer.track.AudioPlaylist
import com.sedmelluq.discord.lavaplayer.track.AudioTrack
import dev.lavalink.youtube.YoutubeAudioSourceManager
import dev.lavalink.youtube.YoutubeSourceOptions
import dev.lavalink.youtube.clients.AndroidVr
import dev.lavalink.youtube.clients.ClientOptions
import dev.lavalink.youtube.clients.MWeb
import dev.lavalink.youtube.clients.Music
import dev.lavalink.youtube.clients.Tv
import dev.lavalink.youtube.clients.TvHtml5Simply
import dev.lavalink.youtube.clients.Web
import net.dv8tion.jda.api.entities.Guild
import net.dv8tion.jda.api.entities.channel.middleman.MessageChannel
import org.slf4j.LoggerFactory
import pt.paulinoo.dbotkt.config.GuildSettingsStore
import pt.paulinoo.dbotkt.embed.Embed
import pt.paulinoo.dbotkt.embed.EmbedLevel
import pt.paulinoo.dbotkt.player.embed.PlayerMessageManager
import pt.paulinoo.dbotkt.player.lyrics.LrcLibLyricsManager
import pt.paulinoo.dbotkt.player.lyrics.LrcLibResult
import pt.paulinoo.dbotkt.player.lyrics.LyricsSearchResult
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class LavaAudioManager(
    private val guildSettings: GuildSettingsStore,
) : AudioManager {
    private val logger = LoggerFactory.getLogger(LavaAudioManager::class.java)

    private val players = ConcurrentHashMap<Long, GuildAudioPlayer>()

    val playerManager = DefaultAudioPlayerManager()

    private val lrcLib = LrcLibLyricsManager()

    init {
        val mirroringResolver = DefaultMirroringAudioTrackResolver(null)

        val spotifyMarket = System.getenv("SPOTIFY_MARKET")?.takeIf { it.isNotBlank() } ?: "US"

        val spotifySourceManager =
            SpotifySourceManager(
                System.getenv("SPOTIFY_CLIENT_ID")
                    ?: throw IllegalArgumentException("Missing SPOTIFY_CLIENT_ID"),
                System.getenv("SPOTIFY_CLIENT_SECRET")
                    ?: throw IllegalArgumentException("Missing SPOTIFY_CLIENT_SECRET"),
                spotifyMarket,
                playerManager,
                mirroringResolver,
            )
        playerManager.registerSourceManager(spotifySourceManager)

        val ytOptions = YoutubeSourceOptions()
        val ytCipher = System.getenv("YT_CIPHER")
        val ytCipherPassword = System.getenv("YT_CIPHER_PASSWORD")
        if (!ytCipher.isNullOrBlank() && !ytCipherPassword.isNullOrBlank()) {
            ytOptions.setRemoteCipher(ytCipher, ytCipherPassword, null)
            logger.info("YouTube remote cipher enabled.")
        } else {
            logger.info("YouTube remote cipher not configured; using built-in signature handling.")
        }
        val youtubeSourceManager =
            YoutubeAudioSourceManager(
                ytOptions,
                Tv(),
                TvHtml5Simply(),
                AndroidVr(),
                Web(),
                MWeb(),
                Music(
                    ClientOptions().apply {
                        videoLoading = false
                        playback = false
                        playlistLoading = false
                        searching = true
                    },
                ),
            )
        val ytRefreshToken = System.getenv("YT_REFRESH_TOKEN")
        if (!ytRefreshToken.isNullOrBlank()) {
            youtubeSourceManager.useOauth2(ytRefreshToken, true)
            logger.info("YouTube OAuth2 enabled via refresh token.")
        }

        // Optional yt-dlp backend. When YTDLP_PATH is set it is registered *before* the
        // native youtube-source, so it handles YouTube URLs and "ytsearch:" queries first
        // (it shares the same prefix), with the native source kept as a fallback.
        val ytdlpPath = System.getenv("YTDLP_PATH")
        if (!ytdlpPath.isNullOrBlank()) {
            playerManager.registerSourceManager(YtdlpAudioSourceManager(ytdlpPath))
            logger.info("yt-dlp source enabled (binary: {}); native youtube-source kept as fallback.", ytdlpPath)
        }

        playerManager.registerSourceManager(youtubeSourceManager)

        AudioSourceManagers.registerLocalSource(playerManager)

        playerManager.configuration.apply {
            resamplingQuality = AudioConfiguration.ResamplingQuality.HIGH
            opusEncodingQuality = 10
            outputFormat = StandardAudioDataFormats.DISCORD_OPUS
        }
    }

    private fun getOrCreatePlayer(
        guild: Guild,
        channel: MessageChannel,
    ): GuildAudioPlayer {
        val player =
            players.computeIfAbsent(guild.idLong) {
                val created = GuildAudioPlayer(playerManager.createPlayer())
                val scheduler = TrackScheduler(created, guild, channel, this)
                created.scheduler = scheduler
                created.player.addListener(scheduler)
                guild.audioManager.sendingHandler = LavaPlayerAudioSendHandler(created.player)
                applyPersistedSettings(created, guild.idLong)
                created
            }
        player.scheduler?.updateChannel(channel)
        return player
    }

    /** Restores the guild's saved volume and equalizer onto a freshly created player. */
    private fun applyPersistedSettings(
        player: GuildAudioPlayer,
        guildId: Long,
    ) {
        val saved = guildSettings.get(guildId)
        saved.volume?.let { player.player.volume = it }

        val preset = EqualizerPreset.fromId(saved.equalizer) ?: EqualizerPreset.FLAT
        player.equalizerPreset = preset
        if (preset != EqualizerPreset.FLAT) {
            preset.gains.forEachIndexed { band, gain -> player.equalizerFactory.setGain(band, gain) }
            player.player.setFilterFactory(player.equalizerFactory)
        }
    }

    private fun loadAndPlay(
        channel: MessageChannel,
        guild: Guild,
        trackUrl: String,
        requesterId: Long,
        queueAll: Boolean,
    ) {
        val player = getOrCreatePlayer(guild, channel)
        playerManager.loadItemOrdered(
            player,
            trackUrl,
            object : AudioLoadResultHandler {
                override fun trackLoaded(track: AudioTrack) {
                    if (players[guild.idLong] !== player) return
                    track.userData = TrackMetadata(requesterId = requesterId)
                    if (!player.startOrQueue(listOf(track))) {
                        logger.info("Added track to queue: ${track.info.title}")
                        val embed =
                            Embed.create(
                                EmbedLevel.INFO,
                                "Track Added",
                                "Added track: ${track.info.title} - ${track.info.author} to the queue.",
                            ).build()
                        channel.sendMessageEmbeds(embed).queue {
                            PlayerMessageManager.sendOrUpdatePlayerMessage(channel, guild, this@LavaAudioManager)
                            it.delete().queueAfter(10, TimeUnit.SECONDS)
                        }
                    } else {
                        logger.info("Playing track immediately: ${track.info.title}")
                        val embed =
                            Embed.create(
                                EmbedLevel.INFO,
                                "Now Playing",
                                "Now playing: ${track.info.title} - ${track.info.author}",
                            ).build()
                        channel.sendMessageEmbeds(embed).queue {
                            it.delete().queueAfter(10, TimeUnit.SECONDS)
                        }
                    }
                }

                override fun playlistLoaded(playlist: AudioPlaylist) {
                    if (players[guild.idLong] !== player) return
                    playlist.tracks.forEach { it.userData = TrackMetadata(requesterId) }
                    val firstTrack = playlist.selectedTrack ?: playlist.tracks.firstOrNull()
                    if (firstTrack != null) {
                        firstTrack.userData = TrackMetadata(requesterId)
                        val orderedTracks = listOf(firstTrack) + playlist.tracks.filterNot { it === firstTrack }
                        if (queueAll) {
                            player.startOrQueue(orderedTracks)
                            PlayerMessageManager.sendOrUpdatePlayerMessage(channel, guild, this@LavaAudioManager)
                            logger.info("Playlist loaded: ${playlist.name}, queue size is now ${player.queueSize()}")
                            val embed =
                                Embed.create(
                                    EmbedLevel.INFO,
                                    "Playlist Loaded",
                                    "Added ${playlist.tracks.size} tracks from playlist: ${playlist.name} to the queue.",
                                ).build()
                            channel.sendMessageEmbeds(embed).queue {
                                it.delete().queueAfter(10, TimeUnit.SECONDS)
                            }
                        } else {
                            val started = player.startOrQueue(listOf(firstTrack))
                            if (started) {
                                logger.info("Now playing: ${firstTrack.info.title}")
                                val embed =
                                    Embed.create(
                                        EmbedLevel.INFO,
                                        "Now Playing",
                                        "Now playing: ${firstTrack.info.title} - ${firstTrack.info.author}",
                                    ).build()
                                channel.sendMessageEmbeds(embed).queue {
                                    it.delete().queueAfter(10, TimeUnit.SECONDS)
                                }
                            } else {
                                logger.info("Loaded only the first track from playlist: ${firstTrack.info.title}")
                                val embed =
                                    Embed.create(
                                        EmbedLevel.INFO,
                                        "Track Loaded",
                                        "Added track: ${firstTrack.info.title} - ${firstTrack.info.author} to the queue.",
                                    ).build()
                                channel.sendMessageEmbeds(embed).queue {
                                    PlayerMessageManager.sendOrUpdatePlayerMessage(channel, guild, this@LavaAudioManager)
                                    it.delete().queueAfter(10, TimeUnit.SECONDS)
                                }
                            }
                        }
                    }
                }

                override fun noMatches() {
                    if (players[guild.idLong] !== player) return
                    logger.warn("No matches found for $trackUrl")
                    val embed =
                        Embed.create(
                            EmbedLevel.ERROR,
                            "No Matches Found",
                            "No matches found for the provided URL: $trackUrl",
                        ).build()
                    channel.sendMessageEmbeds(embed).queue {
                        it.delete().queueAfter(10, TimeUnit.SECONDS)
                    }
                    PlayerMessageManager.sendOrUpdatePlayerMessage(channel, guild, this@LavaAudioManager)
                    releaseIdlePlayer(channel, guild, player)
                }

                override fun loadFailed(exception: FriendlyException) {
                    if (players[guild.idLong] !== player) return
                    logger.error("Track load failed", exception)
                    val embed =
                        Embed.create(
                            EmbedLevel.ERROR,
                            "Track Load Failed",
                            "Failed to load track: ${exception.message}",
                        ).build()
                    channel.sendMessageEmbeds(embed).queue {
                        it.delete().queueAfter(10, TimeUnit.SECONDS)
                    }
                    PlayerMessageManager.sendOrUpdatePlayerMessage(channel, guild, this@LavaAudioManager)
                    releaseIdlePlayer(channel, guild, player)
                }
            },
        )
    }

    override fun loadAndPlayPlaylist(
        channel: MessageChannel,
        guild: Guild,
        trackUrl: String,
        requesterId: Long,
    ) {
        loadAndPlay(channel, guild, trackUrl, requesterId, queueAll = true)
    }

    private fun releaseIdlePlayer(
        channel: MessageChannel,
        guild: Guild,
        player: GuildAudioPlayer,
    ) {
        if (player.player.playingTrack == null && player.isQueueEmpty() && players[guild.idLong] === player) {
            stop(channel, guild)
        }
    }

    override fun loadAndPlaySong(
        channel: MessageChannel,
        guild: Guild,
        trackUrl: String,
        requesterId: Long,
    ) {
        loadAndPlay(channel, guild, trackUrl, requesterId, queueAll = false)
    }

    override fun pause(
        channel: MessageChannel,
        guild: Guild,
    ): AudioActionResult {
        val player = players[guild.idLong] ?: return AudioActionResult.NO_PLAYER
        if (player.player.playingTrack == null) return AudioActionResult.NOTHING_PLAYING
        player.player.isPaused = true
        logger.info("Paused playback in guild ${guild.name}")
        PlayerMessageManager.sendOrUpdatePlayerMessage(channel, guild, this)
        return AudioActionResult.SUCCESS
    }

    override fun togglePause(
        channel: MessageChannel,
        guild: Guild,
    ): AudioActionResult {
        val guildPlayer = players[guild.idLong] ?: return AudioActionResult.NO_PLAYER
        val player = guildPlayer.player
        if (player.playingTrack == null) return AudioActionResult.NOTHING_PLAYING
        player.isPaused = !player.isPaused
        logger.info(
            if (player.isPaused) {
                "Paused playback in guild ${guild.name}"
            } else {
                "Resumed playback in guild ${guild.name}"
            },
        )
        PlayerMessageManager.sendOrUpdatePlayerMessage(channel, guild, this)
        return AudioActionResult.SUCCESS
    }

    override fun isPaused(guild: Guild): Boolean = players[guild.idLong]?.isPaused ?: false

    override fun resume(
        channel: MessageChannel,
        guild: Guild,
    ): AudioActionResult {
        val player = players[guild.idLong] ?: return AudioActionResult.NO_PLAYER
        if (player.player.playingTrack == null) return AudioActionResult.NOTHING_PLAYING
        player.player.isPaused = false
        logger.info("Resumed playback in guild ${guild.name}")
        PlayerMessageManager.sendOrUpdatePlayerMessage(channel, guild, this)
        return AudioActionResult.SUCCESS
    }

    override fun stop(
        channel: MessageChannel,
        guild: Guild,
    ): AudioActionResult {
        val player = players.remove(guild.idLong) ?: return AudioActionResult.NO_PLAYER
        player.player.stopTrack()
        player.scheduler?.shutdown()
        player.player.destroy()
        PlayerMessageManager.removePlayerMessage(guild)
        player.clearQueue()
        guild.audioManager.closeAudioConnection()
        logger.info("Stopped playback and cleared queue in guild ${guild.name}")
        return AudioActionResult.SUCCESS
    }

    override fun skip(
        channel: MessageChannel,
        guild: Guild,
    ): AudioActionResult {
        val player = players[guild.idLong] ?: return AudioActionResult.NO_PLAYER
        val nextTrack = player.playNext()
        if (nextTrack == null) {
            logger.info("No more tracks to skip to in guild ${guild.name}")
            return AudioActionResult.EMPTY_QUEUE
        }
        logger.info("Skipped to next track: ${nextTrack.info.title} in guild ${guild.name}")
        PlayerMessageManager.sendOrUpdatePlayerMessage(channel, guild, this)
        return AudioActionResult.SUCCESS
    }

    override fun skipTo(
        channel: MessageChannel,
        guild: Guild,
        trackNumber: Int,
    ): AudioActionResult {
        val player = players[guild.idLong] ?: return AudioActionResult.NO_PLAYER
        val trackToSkipTo = player.skipToAndPlay(trackNumber)
        if (trackToSkipTo == null) {
            logger.warn("Invalid track number: $trackNumber in guild ${guild.name}")
            return AudioActionResult.INVALID_POSITION
        }
        logger.info("Skipped to track number $trackNumber in guild ${guild.name}")
        PlayerMessageManager.sendOrUpdatePlayerMessage(channel, guild, this)
        return AudioActionResult.SUCCESS
    }

    override fun setVolume(
        channel: MessageChannel,
        guild: Guild,
        volume: Int,
    ): AudioActionResult {
        val player = players[guild.idLong] ?: return AudioActionResult.NO_PLAYER
        player.player.volume = volume
        guildSettings.update(guild.idLong) { it.copy(volume = volume) }
        logger.info("Set volume to $volume in guild ${guild.name}")
        PlayerMessageManager.sendOrUpdatePlayerMessage(channel, guild, this)
        return AudioActionResult.SUCCESS
    }

    override fun swap(
        channel: MessageChannel,
        guild: Guild,
        first: Int,
        second: Int,
    ): AudioActionResult {
        val player = players[guild.idLong] ?: return AudioActionResult.NO_PLAYER
        if (!player.swap(first - 1, second - 1)) {
            logger.warn("Invalid track indices: $first, $second in guild ${guild.name}")
            return AudioActionResult.INVALID_POSITION
        }

        logger.info("Swapped tracks at indices $first and $second in guild ${guild.name}")
        PlayerMessageManager.sendOrUpdatePlayerMessage(channel, guild, this)
        return AudioActionResult.SUCCESS
    }

    override fun remove(
        channel: MessageChannel,
        guild: Guild,
        trackNumber: Int,
    ): AudioActionResult {
        val player = players[guild.idLong] ?: return AudioActionResult.NO_PLAYER
        val removedTrack = player.removeAt(trackNumber)
        if (removedTrack == null) {
            logger.warn("Invalid track number: $trackNumber in guild ${guild.name}")
            return AudioActionResult.INVALID_POSITION
        }
        logger.info("Removed track: ${removedTrack.info.title} at index $trackNumber in guild ${guild.name}")
        PlayerMessageManager.sendOrUpdatePlayerMessage(channel, guild, this)
        return AudioActionResult.SUCCESS
    }

    override fun shuffle(
        channel: MessageChannel,
        guild: Guild,
    ): AudioActionResult {
        val player = players[guild.idLong] ?: return AudioActionResult.NO_PLAYER
        if (player.isQueueEmpty()) {
            logger.warn("Cannot shuffle an empty queue in guild ${guild.name}")
            return AudioActionResult.EMPTY_QUEUE
        }
        player.shuffleQueue()
        logger.info("Shuffled the queue in guild ${guild.name}, new size is ${player.queueSize()}")
        PlayerMessageManager.sendOrUpdatePlayerMessage(channel, guild, this)
        return AudioActionResult.SUCCESS
    }

    override fun reverse(
        channel: MessageChannel,
        guild: Guild,
    ): AudioActionResult {
        val player = players[guild.idLong] ?: return AudioActionResult.NO_PLAYER
        if (player.isQueueEmpty()) {
            logger.warn("Cannot reverse an empty queue in guild ${guild.name}")
            return AudioActionResult.EMPTY_QUEUE
        }
        player.reverseQueue()
        logger.info("Reversed the queue in guild ${guild.name}, new size is ${player.queueSize()}")
        PlayerMessageManager.sendOrUpdatePlayerMessage(channel, guild, this)
        return AudioActionResult.SUCCESS
    }

    override fun toggleLoop(
        channel: MessageChannel,
        guild: Guild,
    ): AudioActionResult {
        val player = players[guild.idLong] ?: return AudioActionResult.NO_PLAYER

        player.loopMode =
            when (player.loopMode) {
                LoopMode.NONE -> LoopMode.SINGLE
                LoopMode.SINGLE -> if (player.isQueueEmpty()) LoopMode.NONE else LoopMode.QUEUE
                LoopMode.QUEUE -> LoopMode.NONE
            }

        val modeText =
            when (player.loopMode) {
                LoopMode.NONE -> "disabled looping"
                LoopMode.SINGLE -> "enabled **single-track loop**"
                LoopMode.QUEUE -> "enabled **queue loop**"
            }

        logger.info("Loop mode set to ${player.loopMode} in guild ${guild.name}")

        val embed =
            Embed.create(
                EmbedLevel.INFO,
                "Loop Mode Updated",
                "Loop mode is now set to $modeText.",
            ).build()

        channel.sendMessageEmbeds(embed).queue {
            it.delete().queueAfter(10, TimeUnit.SECONDS)
        }

        PlayerMessageManager.sendOrUpdatePlayerMessage(channel, guild, this)
        return AudioActionResult.SUCCESS
    }

    override fun setEqualizer(
        channel: MessageChannel,
        guild: Guild,
        preset: EqualizerPreset,
    ): AudioActionResult {
        val player = players[guild.idLong] ?: return AudioActionResult.NO_PLAYER
        player.equalizerPreset = preset

        if (preset == EqualizerPreset.FLAT) {
            // Bypass the filter chain entirely so flat playback adds zero CPU cost.
            player.player.setFilterFactory(null)
        } else {
            preset.gains.forEachIndexed { band, gain ->
                player.equalizerFactory.setGain(band, gain)
            }
            player.player.setFilterFactory(player.equalizerFactory)
        }

        guildSettings.update(guild.idLong) { it.copy(equalizer = preset.id) }
        logger.info("Set equalizer to ${preset.displayName} in guild ${guild.name}")
        PlayerMessageManager.sendOrUpdatePlayerMessage(channel, guild, this)
        return AudioActionResult.SUCCESS
    }

    override fun getGuildPlayer(guild: Guild): GuildAudioPlayer? = players[guild.idLong]

    override fun clearQueue(
        channel: MessageChannel,
        guild: Guild,
    ): AudioActionResult {
        val player = players[guild.idLong] ?: return AudioActionResult.NO_PLAYER
        if (player.isQueueEmpty()) return AudioActionResult.EMPTY_QUEUE
        player.clearQueue()
        logger.info("Cleared the queue in guild ${guild.name}")
        PlayerMessageManager.sendOrUpdatePlayerMessage(channel, guild, this)
        return AudioActionResult.SUCCESS
    }

    override fun searchLyrics(guild: Guild): LyricsSearchResult {
        val track = players[guild.idLong]?.player?.playingTrack ?: return LyricsSearchResult(emptyList(), null)
        return lrcLib.searchForTrack(track)
    }

    override fun getLyricsResult(id: Long): LrcLibResult? = lrcLib.getById(id)

    override fun getAudioStats(): AudioStats {
        val snapshot = players.values.toList()
        val playing = snapshot.count { it.player.playingTrack != null && !it.isPaused }
        val paused = snapshot.count { it.isPaused }
        val queues = snapshot.map { it.queueSnapshot() }
        val queuedTracks = queues.sumOf { it.size }
        val queuedDurationMs = queues.sumOf { queue -> queue.sumOf { it.duration } }

        return AudioStats(
            totalPlayers = snapshot.size,
            playing = playing,
            paused = paused,
            queuedTracks = queuedTracks,
            queuedDurationMs = queuedDurationMs,
        )
    }

    override fun shutdown() {
        players.values.forEach { player ->
            player.scheduler?.shutdown()
            player.player.destroy()
            player.clearQueue()
        }
        players.clear()
        try {
            lrcLib.shutdown()
        } finally {
            playerManager.shutdown()
        }
    }
}
