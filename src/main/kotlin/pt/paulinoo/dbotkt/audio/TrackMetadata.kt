package pt.paulinoo.dbotkt.audio

import com.sedmelluq.discord.lavaplayer.track.AudioTrack

/** What the bot attaches to every queued track. */
data class TrackMetadata(val requesterId: Long)

val AudioTrack.requesterId: Long?
    get() = (userData as? TrackMetadata)?.requesterId
