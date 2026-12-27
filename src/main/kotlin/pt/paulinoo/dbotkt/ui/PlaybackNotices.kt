package pt.paulinoo.dbotkt.ui

import com.sedmelluq.discord.lavaplayer.track.AudioTrack
import pt.paulinoo.dbotkt.audio.GuildPlayer
import pt.paulinoo.dbotkt.audio.PlayerListener
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** Tells the channel about things that happen without anyone running a command. */
class PlaybackNotices : PlayerListener {
    override fun onTrackFailed(
        player: GuildPlayer,
        track: AudioTrack,
        reason: String,
    ) = player.channel.sendTransient(
        Embeds.message(EmbedLevel.ERROR, "Could not play ${track.link}: ${reason.truncate(300)}", "Track Failed"),
        30.seconds,
    )

    override fun onQueueFinished(
        player: GuildPlayer,
        idleTimeout: Duration,
    ) = player.channel.sendTransient(
        Embeds.message(
            EmbedLevel.INFO,
            "The queue is empty. I will leave the channel in ${idleTimeout.inWholeMinutes} minutes if no new songs are added.",
            "Queue Finished",
        ),
        1.minutes,
    )

    override fun onIdleTimeout(
        player: GuildPlayer,
        idleTimeout: Duration,
    ) = player.channel.sendTransient(
        Embeds.message(
            EmbedLevel.INFO,
            "I have been inactive for ${idleTimeout.inWholeMinutes} minutes. Leaving the voice channel.",
            "Leaving Voice Channel",
        ),
        1.minutes,
    )
}
