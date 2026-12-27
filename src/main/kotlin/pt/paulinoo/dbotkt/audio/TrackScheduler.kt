package pt.paulinoo.dbotkt.audio

import com.sedmelluq.discord.lavaplayer.player.AudioPlayer
import com.sedmelluq.discord.lavaplayer.player.event.AudioEventAdapter
import com.sedmelluq.discord.lavaplayer.tools.FriendlyException
import com.sedmelluq.discord.lavaplayer.track.AudioTrack
import com.sedmelluq.discord.lavaplayer.track.AudioTrackEndReason
import org.slf4j.LoggerFactory

/** Keeps a [GuildPlayer] moving through its queue in response to Lavaplayer events. */
class TrackScheduler(
    private val player: GuildPlayer,
    private val callbacks: Callbacks,
) : AudioEventAdapter() {
    interface Callbacks {
        fun trackStarted(player: GuildPlayer)

        fun pauseChanged(player: GuildPlayer)

        fun trackFailed(
            player: GuildPlayer,
            track: AudioTrack,
            reason: String,
        )

        fun queueFinished(player: GuildPlayer)
    }

    private val logger = LoggerFactory.getLogger(TrackScheduler::class.java)

    /** Lavaplayer reports a track that broke midway as finished, so failures are remembered here. */
    @Volatile
    private var failedTrack: AudioTrack? = null

    override fun onTrackStart(
        player: AudioPlayer,
        track: AudioTrack,
    ) {
        this.player.prepareNextBeforeEndOf(track)
        callbacks.trackStarted(this.player)
    }

    override fun onPlayerPause(player: AudioPlayer) = callbacks.pauseChanged(this.player)

    override fun onPlayerResume(player: AudioPlayer) = callbacks.pauseChanged(this.player)

    override fun onTrackEnd(
        player: AudioPlayer,
        track: AudioTrack,
        endReason: AudioTrackEndReason,
    ) {
        val failed = endReason == AudioTrackEndReason.LOAD_FAILED || failedTrack === track
        failedTrack = null
        if (!endReason.mayStartNext) return

        this.player.advanceAfter(track, failed)
        if (this.player.currentTrack == null) callbacks.queueFinished(this.player)
    }

    override fun onTrackException(
        player: AudioPlayer,
        track: AudioTrack,
        exception: FriendlyException,
    ) {
        failedTrack = track
        logger.warn("Track '{}' failed in guild {}", track.info.title, this.player.guild.id, exception)
        callbacks.trackFailed(this.player, track, exception.message ?: "unknown error")
    }

    /** Lavaplayer only reports a stuck track; without skipping it the queue would never move on. */
    override fun onTrackStuck(
        player: AudioPlayer,
        track: AudioTrack,
        thresholdMs: Long,
    ) {
        if (this.player.currentTrack !== track) return
        logger.warn("Track '{}' sent no audio for {} ms in guild {}", track.info.title, thresholdMs, this.player.guild.id)
        callbacks.trackFailed(this.player, track, "no audio was received")
        if (!this.player.skip()) callbacks.queueFinished(this.player)
    }
}
