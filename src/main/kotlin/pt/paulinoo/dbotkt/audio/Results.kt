package pt.paulinoo.dbotkt.audio

import com.sedmelluq.discord.lavaplayer.track.AudioTrack

/** Outcome of an action on an existing player. */
enum class ActionResult {
    SUCCESS,
    NO_PLAYER,
    NOTHING_PLAYING,
    EMPTY_QUEUE,
    INVALID_POSITION,
    NOT_SEEKABLE,
    INVALID_TIME,
}

/** Outcome of looking something up and adding it to a player. */
sealed interface LoadResult {
    data class Started(val track: AudioTrack) : LoadResult

    data class Queued(val track: AudioTrack) : LoadResult

    data class PlaylistQueued(val name: String, val trackCount: Int) : LoadResult

    data object NoMatches : LoadResult

    data class Failed(val reason: String) : LoadResult

    /** Playback was stopped while the lookup was still running. */
    data object Cancelled : LoadResult
}

data class AudioStats(
    val totalPlayers: Int,
    val playing: Int,
    val paused: Int,
    val queuedTracks: Int,
    val queuedDurationMs: Long,
)
