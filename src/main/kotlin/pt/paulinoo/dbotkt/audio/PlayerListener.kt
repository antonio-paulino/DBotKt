package pt.paulinoo.dbotkt.audio

import com.sedmelluq.discord.lavaplayer.track.AudioTrack
import kotlin.time.Duration

/**
 * Notified about what happens to guild players, so the audio code needs no knowledge of how it is
 * shown. Callbacks may run on Lavaplayer's or JDA's audio threads and must not block.
 */
interface PlayerListener {
    /** The track, queue, volume, loop mode, equalizer or pause state changed. */
    fun onPlayerChanged(player: GuildPlayer) = Unit

    fun onTrackFailed(
        player: GuildPlayer,
        track: AudioTrack,
        reason: String,
    ) = Unit

    /** The queue ran out; the bot leaves after [idleTimeout] unless something new is played. */
    fun onQueueFinished(
        player: GuildPlayer,
        idleTimeout: Duration,
    ) = Unit

    /** The idle timeout passed and the bot is about to leave. */
    fun onIdleTimeout(
        player: GuildPlayer,
        idleTimeout: Duration,
    ) = Unit

    fun onPlayerClosed(player: GuildPlayer) = Unit
}
