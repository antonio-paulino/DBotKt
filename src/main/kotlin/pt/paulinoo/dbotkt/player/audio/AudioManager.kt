package pt.paulinoo.dbotkt.player.audio

import net.dv8tion.jda.api.entities.Guild
import net.dv8tion.jda.api.entities.channel.middleman.MessageChannel
import pt.paulinoo.dbotkt.player.lyrics.LrcLibResult
import pt.paulinoo.dbotkt.player.lyrics.LyricsSearchResult

data class AudioStats(
    val totalPlayers: Int,
    val playing: Int,
    val paused: Int,
    val queuedTracks: Int,
    val queuedDurationMs: Long,
)

enum class AudioActionResult {
    SUCCESS,
    NO_PLAYER,
    NOTHING_PLAYING,
    EMPTY_QUEUE,
    INVALID_POSITION,
}

interface AudioManager {
    fun getAudioStats(): AudioStats

    fun loadAndPlayPlaylist(
        channel: MessageChannel,
        guild: Guild,
        trackUrl: String,
        requesterId: Long,
    )

    fun loadAndPlaySong(
        channel: MessageChannel,
        guild: Guild,
        trackUrl: String,
        requesterId: Long,
    )

    fun pause(
        channel: MessageChannel,
        guild: Guild,
    ): AudioActionResult

    fun togglePause(
        channel: MessageChannel,
        guild: Guild,
    ): AudioActionResult

    fun resume(
        channel: MessageChannel,
        guild: Guild,
    ): AudioActionResult

    fun stop(
        channel: MessageChannel,
        guild: Guild,
    ): AudioActionResult

    fun skip(
        channel: MessageChannel,
        guild: Guild,
    ): AudioActionResult

    fun skipTo(
        channel: MessageChannel,
        guild: Guild,
        trackNumber: Int,
    ): AudioActionResult

    fun setVolume(
        channel: MessageChannel,
        guild: Guild,
        volume: Int,
    ): AudioActionResult

    fun swap(
        channel: MessageChannel,
        guild: Guild,
        first: Int,
        second: Int,
    ): AudioActionResult

    fun remove(
        channel: MessageChannel,
        guild: Guild,
        trackNumber: Int,
    ): AudioActionResult

    fun shuffle(
        channel: MessageChannel,
        guild: Guild,
    ): AudioActionResult

    fun reverse(
        channel: MessageChannel,
        guild: Guild,
    ): AudioActionResult

    fun toggleLoop(
        channel: MessageChannel,
        guild: Guild,
    ): AudioActionResult

    fun setEqualizer(
        channel: MessageChannel,
        guild: Guild,
        preset: EqualizerPreset,
    ): AudioActionResult

    fun getGuildPlayer(guild: Guild): GuildAudioPlayer?

    fun clearQueue(
        channel: MessageChannel,
        guild: Guild,
    ): AudioActionResult

    fun searchLyrics(guild: Guild): LyricsSearchResult

    fun getLyricsResult(id: Long): LrcLibResult?

    fun isPaused(guild: Guild): Boolean

    fun shutdown()
}
