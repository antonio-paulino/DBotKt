package pt.paulinoo.dbotkt.audio

import com.sedmelluq.discord.lavaplayer.player.AudioLoadResultHandler
import com.sedmelluq.discord.lavaplayer.player.AudioPlayerManager
import com.sedmelluq.discord.lavaplayer.tools.FriendlyException
import com.sedmelluq.discord.lavaplayer.track.AudioPlaylist
import com.sedmelluq.discord.lavaplayer.track.AudioTrack
import dev.lavalink.youtube.track.YoutubeAudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import net.dv8tion.jda.api.entities.Guild
import net.dv8tion.jda.api.entities.channel.middleman.AudioChannel
import net.dv8tion.jda.api.entities.channel.middleman.MessageChannel
import org.slf4j.LoggerFactory
import pt.paulinoo.dbotkt.monitoring.BotMetrics
import pt.paulinoo.dbotkt.monitoring.YoutubeBackend
import pt.paulinoo.dbotkt.settings.GuildSettingsStore
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

/** Owns every server's player and is the only entry point for controlling playback. */
class MusicService(
    private val playerManager: AudioPlayerManager,
    private val settings: GuildSettingsStore,
    private val metrics: BotMetrics,
    private val listeners: List<PlayerListener>,
    private val scope: CoroutineScope,
    private val idleTimeout: Duration = 5.minutes,
    /** Gets a track ready to start without a pause. */
    private val prepare: (AudioTrack) -> Unit = {},
) : AutoCloseable {
    private val logger = LoggerFactory.getLogger(MusicService::class.java)
    private val players = ConcurrentHashMap<Long, GuildPlayer>()

    fun player(guildId: Long): GuildPlayer? = players[guildId]

    /** Looks [query] up and starts or queues what it finds. A search only adds its first result. */
    suspend fun play(
        guild: Guild,
        channel: MessageChannel,
        voiceChannel: AudioChannel,
        query: TrackQuery,
        requesterId: Long,
    ): LoadResult {
        val isConnecting = connect(voiceChannel, guild)
        val player = players.computeIfAbsent(guild.idLong) { openPlayer(guild, channel) }
        player.channel = channel

        try {
            return player.trackLoad {
                val loaded = withTimeoutOrNull(LOAD_TIMEOUT) { load(player, query.identifier) }
                when {
                    players[guild.idLong] !== player -> LoadResult.Cancelled
                    loaded == null -> LoadResult.Failed("the lookup took too long")
                    else -> {
                        // An earlier stop disconnects in the background and may have finished only now.
                        if (!isConnecting) connect(voiceChannel, guild)
                        enqueue(player, loaded, query.isSearch, requesterId)
                    }
                }
            }.also { if (it is LoadResult.Failed) logger.warn("Could not load '{}': {}", query.identifier, it.reason) }
        } finally {
            // Nothing to play and nothing was playing before: do not keep an unused voice connection.
            if (player.isIdle && !player.isWaitingToLeave) close(player)
        }
    }

    fun pause(guildId: Long): ActionResult = setPaused(guildId) { true }

    fun resume(guildId: Long): ActionResult = setPaused(guildId) { false }

    fun togglePause(guildId: Long): ActionResult = setPaused(guildId) { !it }

    /** Skips the current track; skipping the last one ends playback. */
    fun skip(guildId: Long): ActionResult =
        withPlayer(guildId) { player ->
            if (player.currentTrack == null && player.isQueueEmpty()) return ActionResult.NOTHING_PLAYING
            if (!player.skip()) finishQueue(player)
            ActionResult.SUCCESS
        }

    /** Jumps to a one-based queue [position]. */
    fun skipTo(
        guildId: Long,
        position: Int,
    ): ActionResult =
        withPlayer(guildId) { player ->
            if (player.skipTo(position - 1)) ActionResult.SUCCESS else ActionResult.INVALID_POSITION
        }

    fun seek(
        guildId: Long,
        position: Duration,
    ): ActionResult =
        withPlayer(guildId) { player ->
            val track = player.currentTrack ?: return ActionResult.NOTHING_PLAYING
            when {
                !track.isSeekable -> ActionResult.NOT_SEEKABLE
                position.isNegative() || position >= track.duration.milliseconds -> ActionResult.INVALID_TIME
                else -> {
                    track.position = position.inWholeMilliseconds
                    ActionResult.SUCCESS
                }
            }
        }

    /** Sets and remembers the server's volume. */
    fun setVolume(
        guildId: Long,
        volume: Int,
    ): ActionResult =
        change(guildId) { player ->
            settings.update(guildId) { it.copy(volume = volume) }
            player.volume = volume
            ActionResult.SUCCESS
        }

    /** Sets and remembers the server's equalizer. */
    fun setEqualizer(
        guildId: Long,
        preset: EqualizerPreset,
    ): ActionResult =
        change(guildId) { player ->
            settings.update(guildId) { it.copy(equalizer = preset) }
            player.applyEqualizer(preset)
            ActionResult.SUCCESS
        }

    /** Sets the loop mode, or moves to the next one when [mode] is null. */
    fun setLoop(
        guildId: Long,
        mode: LoopMode?,
    ): ActionResult =
        change(guildId) { player ->
            player.loopMode = mode ?: player.loopMode.next()
            ActionResult.SUCCESS
        }

    /** Swaps two one-based queue positions. */
    fun swap(
        guildId: Long,
        first: Int,
        second: Int,
    ): ActionResult =
        change(guildId) { player ->
            if (player.swap(first - 1, second - 1)) ActionResult.SUCCESS else ActionResult.INVALID_POSITION
        }

    /** Removes the track at a one-based queue [position]. */
    fun remove(
        guildId: Long,
        position: Int,
    ): ActionResult =
        change(guildId) { player ->
            if (player.removeAt(position - 1) != null) ActionResult.SUCCESS else ActionResult.INVALID_POSITION
        }

    fun shuffle(guildId: Long): ActionResult = changeQueue(guildId, GuildPlayer::shuffleQueue)

    fun reverse(guildId: Long): ActionResult = changeQueue(guildId, GuildPlayer::reverseQueue)

    fun clearQueue(guildId: Long): ActionResult = changeQueue(guildId, GuildPlayer::clearQueue)

    /** Stops playback, drops the queue and leaves the voice channel. */
    fun stop(guild: Guild): ActionResult {
        val player = players[guild.idLong]
        if (player == null) {
            guild.audioManager.closeAudioConnection()
            return ActionResult.NO_PLAYER
        }
        close(player)
        return ActionResult.SUCCESS
    }

    fun stats(): AudioStats {
        val snapshot = players.values.toList()
        val queued = snapshot.flatMap { it.queueSnapshot() }
        return AudioStats(
            totalPlayers = snapshot.size,
            playing = snapshot.count { it.currentTrack != null && !it.isPaused },
            paused = snapshot.count { it.isPaused },
            queuedTracks = queued.size,
            queuedDurationMs = queued.totalDurationMs(),
        )
    }

    override fun close() {
        players.values.toList().forEach(::close)
        playerManager.shutdown()
    }

    /** Returns whether a new connection was requested; Discord completes it in the background. */
    private fun connect(
        channel: AudioChannel,
        guild: Guild,
    ): Boolean {
        val audio = guild.audioManager
        if (audio.isConnected) return false
        // The bot never listens, and being deafened saves receiving everyone's audio.
        audio.isSelfDeafened = true
        audio.openAudioConnection(channel)
        return true
    }

    private fun openPlayer(
        guild: Guild,
        channel: MessageChannel,
    ): GuildPlayer {
        val player = GuildPlayer(guild, channel, playerManager.createPlayer(), prepare)
        val saved = settings.get(guild.idLong)
        saved.volume?.let { player.volume = it }
        player.applyEqualizer(saved.equalizer)
        player.audioPlayer.addListener(TrackScheduler(player, schedulerCallbacks))
        guild.audioManager.sendingHandler = OpusSendHandler(player.audioPlayer)
        return player
    }

    private fun close(player: GuildPlayer) {
        var wasOpen = false
        // Done inside the map update, so it cannot detach a new player that is being opened meanwhile.
        players.computeIfPresent(player.guild.idLong) { _, current ->
            if (current !== player) return@computeIfPresent current
            wasOpen = true
            player.guild.audioManager.sendingHandler = null
            player.guild.audioManager.closeAudioConnection()
            null
        }
        if (!wasOpen) return
        player.cancelLeave()
        player.clearQueue()
        player.audioPlayer.destroy()
        listeners.forEach { it.onPlayerClosed(player) }
        logger.info("Closed the player of guild {}", player.guild.id)
    }

    private fun finishQueue(player: GuildPlayer) {
        if (players[player.guild.idLong] !== player) return
        val leave =
            scope.launch {
                delay(idleTimeout)
                if (!player.isIdle) return@launch
                listeners.forEach { it.onIdleTimeout(player, idleTimeout) }
                close(player)
            }
        player.scheduleLeave(leave)
        listeners.forEach { it.onQueueFinished(player, idleTimeout) }
    }

    private fun enqueue(
        player: GuildPlayer,
        loaded: Loaded,
        isSearch: Boolean,
        requesterId: Long,
    ): LoadResult {
        val playlist =
            when (loaded) {
                is Loaded.Failure -> return LoadResult.Failed(loaded.reason)
                is Loaded.Tracks -> loaded
            }
        val tracks = if (isSearch) playlist.tracks.take(1) else playlist.tracks
        val first = tracks.firstOrNull() ?: return LoadResult.NoMatches

        tracks.forEach { it.userData = TrackMetadata(requesterId) }
        val started = player.enqueue(tracks)
        notifyChanged(player)
        return when {
            tracks.size > 1 -> LoadResult.PlaylistQueued(playlist.name.orEmpty(), tracks.size)
            started -> LoadResult.Started(first)
            else -> LoadResult.Queued(first)
        }
    }

    private suspend fun load(
        player: GuildPlayer,
        identifier: String,
    ): Loaded =
        suspendCancellableCoroutine { continuation ->
            val handler =
                object : AudioLoadResultHandler {
                    override fun trackLoaded(track: AudioTrack) = finish(Loaded.Tracks(null, listOf(track)))

                    override fun playlistLoaded(playlist: AudioPlaylist) {
                        // A link to one video of a playlist starts with that video.
                        val selected = playlist.selectedTrack
                        val tracks = listOfNotNull(selected) + playlist.tracks.filterNot { it === selected }
                        finish(Loaded.Tracks(playlist.name, tracks))
                    }

                    override fun noMatches() = finish(Loaded.Tracks(null, emptyList()))

                    override fun loadFailed(exception: FriendlyException) {
                        logger.debug("Lookup of '{}' failed", identifier, exception)
                        finish(Loaded.Failure(exception.message ?: "unknown error"))
                    }

                    private fun finish(loaded: Loaded) {
                        if (continuation.isActive) continuation.resume(loaded)
                    }
                }
            // The key keeps one server's lookups in the order they were requested.
            val future = playerManager.loadItemOrdered(player, identifier, handler)
            continuation.invokeOnCancellation { future.cancel(true) }
        }

    private inline fun setPaused(
        guildId: Long,
        newState: (Boolean) -> Boolean,
    ): ActionResult =
        withPlayer(guildId) { player ->
            if (player.currentTrack == null) return ActionResult.NOTHING_PLAYING
            player.audioPlayer.isPaused = newState(player.isPaused)
            ActionResult.SUCCESS
        }

    private inline fun changeQueue(
        guildId: Long,
        action: (GuildPlayer) -> Unit,
    ): ActionResult =
        change(guildId) { player ->
            if (player.isQueueEmpty()) return ActionResult.EMPTY_QUEUE
            action(player)
            ActionResult.SUCCESS
        }

    private inline fun change(
        guildId: Long,
        action: (GuildPlayer) -> ActionResult,
    ): ActionResult =
        withPlayer(guildId) { player ->
            action(player).also { if (it == ActionResult.SUCCESS) notifyChanged(player) }
        }

    private inline fun withPlayer(
        guildId: Long,
        action: (GuildPlayer) -> ActionResult,
    ): ActionResult = action(players[guildId] ?: return ActionResult.NO_PLAYER)

    private fun notifyChanged(player: GuildPlayer) = listeners.forEach { it.onPlayerChanged(player) }

    private val schedulerCallbacks =
        object : TrackScheduler.Callbacks {
            override fun trackStarted(player: GuildPlayer) {
                metrics.trackPlayed()
                player.currentTrack?.let { track ->
                    // Tracks found by yt-dlp are counted once it is known what delivered their audio.
                    if (track is YoutubeAudioTrack) metrics.youtubePlayed(YoutubeBackend.NATIVE)
                    val info = track.info
                    logger.info("Playing '{}' by {} in {} ({})", info.title, info.author, player.guild.name, info.uri)
                }
                player.cancelLeave()
                notifyChanged(player)
            }

            override fun pauseChanged(player: GuildPlayer) = notifyChanged(player)

            override fun trackFailed(
                player: GuildPlayer,
                track: AudioTrack,
                reason: String,
            ) {
                metrics.errorOccurred()
                listeners.forEach { it.onTrackFailed(player, track, reason) }
            }

            override fun queueFinished(player: GuildPlayer) = finishQueue(player)
        }

    private sealed interface Loaded {
        class Tracks(val name: String?, val tracks: List<AudioTrack>) : Loaded

        class Failure(val reason: String) : Loaded
    }

    private companion object {
        val LOAD_TIMEOUT = 2.minutes
    }
}

/** Total length of the tracks, leaving out live streams, which have no meaningful duration. */
fun List<AudioTrack>.totalDurationMs(): Long = filterNot { it.info.isStream }.sumOf { it.duration }
