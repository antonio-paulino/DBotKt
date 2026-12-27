package pt.paulinoo.dbotkt.audio

import com.sedmelluq.discord.lavaplayer.filter.equalizer.EqualizerFactory
import com.sedmelluq.discord.lavaplayer.player.AudioPlayer
import com.sedmelluq.discord.lavaplayer.track.AudioTrack
import com.sedmelluq.discord.lavaplayer.track.TrackMarker
import com.sedmelluq.discord.lavaplayer.track.TrackMarkerHandler.MarkerState
import kotlinx.coroutines.Job
import net.dv8tion.jda.api.entities.Guild
import net.dv8tion.jda.api.entities.channel.middleman.MessageChannel
import java.util.concurrent.atomic.AtomicInteger

/** Accepted volume levels, in percent. */
val VOLUME_RANGE = 0..200

/**
 * One server's player: the current track, its queue and its sound settings.
 *
 * Locking rule: [audioPlayer] must never be called while [queueLock] is held. Lavaplayer fires
 * its events while holding a lock of its own and our handlers then take [queueLock], so taking
 * the two in the opposite order could deadlock.
 */
class GuildPlayer(
    val guild: Guild,
    /** Where the bot talks about this player: the channel playback was last requested from. */
    @Volatile var channel: MessageChannel,
    internal val audioPlayer: AudioPlayer,
    private val prepare: (AudioTrack) -> Unit = {},
) {
    private val queue = ArrayDeque<AudioTrack>()
    private val queueLock = Any()
    private val equalizerFactory by lazy { EqualizerFactory() }
    private val pendingLoads = AtomicInteger()

    @Volatile
    private var idleJob: Job? = null

    @Volatile
    var loopMode: LoopMode = LoopMode.NONE

    @Volatile
    var equalizer: EqualizerPreset = EqualizerPreset.FLAT
        private set

    val currentTrack: AudioTrack? get() = audioPlayer.playingTrack

    val isPaused: Boolean get() = audioPlayer.isPaused

    var volume: Int
        get() = audioPlayer.volume
        set(value) {
            audioPlayer.volume = value
        }

    /** True when nothing is playing, queued or being looked up. */
    val isIdle: Boolean
        get() = currentTrack == null && pendingLoads.get() == 0 && isQueueEmpty()

    val isWaitingToLeave: Boolean get() = idleJob?.isActive == true

    fun queueSnapshot(): List<AudioTrack> = synchronized(queueLock) { queue.toList() }

    fun queueSize(): Int = synchronized(queueLock) { queue.size }

    fun isQueueEmpty(): Boolean = synchronized(queueLock) { queue.isEmpty() }

    /** Appends [tracks] and starts playing if the player was idle. Returns whether it started. */
    fun enqueue(tracks: List<AudioTrack>): Boolean {
        synchronized(queueLock) { queue.addAll(tracks) }
        val started = startNextIfIdle()
        when {
            started -> endPause()
            currentTrack?.isEnding() == true -> prepareNext()
        }
        return started
    }

    /** Gets the next track ready while [track] plays its last seconds. */
    internal fun prepareNextBeforeEndOf(track: AudioTrack) {
        if (track.info.isStream) return
        val marker =
            TrackMarker(maxOf(0, track.duration - PREPARATION_TIME_MS)) { state ->
                if (state in MARKER_PASSED) prepareNext()
            }
        track.setMarker(marker)
    }

    /** Moves on to the next track. Returns false when there was none, which stops playback. */
    fun skip(): Boolean {
        val next = synchronized(queueLock) { queue.removeFirstOrNull() }
        if (next == null) {
            audioPlayer.stopTrack()
            return false
        }
        audioPlayer.playTrack(next)
        endPause()
        return true
    }

    /** Plays the track at [index], dropping the ones before it. */
    fun skipTo(index: Int): Boolean {
        val selected =
            synchronized(queueLock) {
                if (index !in queue.indices) return false
                repeat(index) { queue.removeFirst() }
                queue.removeFirst()
            }
        audioPlayer.playTrack(selected)
        endPause()
        return true
    }

    /** Continues after [finished] ended by itself, honouring the loop mode. */
    fun advanceAfter(
        finished: AudioTrack,
        failed: Boolean,
    ) {
        // Repeating a track that cannot be played would retry it forever.
        val effectiveLoop = if (failed) LoopMode.NONE else loopMode
        synchronized(queueLock) {
            when (effectiveLoop) {
                LoopMode.NONE -> Unit
                LoopMode.SINGLE -> queue.addFirst(finished.copyForReplay())
                LoopMode.QUEUE -> queue.addLast(finished.copyForReplay())
            }
        }
        startNextIfIdle()
    }

    fun removeAt(index: Int): AudioTrack? =
        synchronized(queueLock) {
            if (index in queue.indices) queue.removeAt(index) else null
        }

    fun swap(
        first: Int,
        second: Int,
    ): Boolean =
        synchronized(queueLock) {
            if (first !in queue.indices || second !in queue.indices) return false
            queue[first] = queue.set(second, queue[first])
            true
        }

    fun shuffleQueue() = reorderQueue { it.shuffled() }

    fun reverseQueue() = reorderQueue { it.reversed() }

    fun clearQueue() = synchronized(queueLock) { queue.clear() }

    fun applyEqualizer(preset: EqualizerPreset) {
        equalizer = preset
        if (preset == EqualizerPreset.FLAT) {
            // No filter at all, so flat playback costs no CPU and Opus sources pass through untouched.
            audioPlayer.setFilterFactory(null)
        } else {
            preset.gains.forEachIndexed(equalizerFactory::setGain)
            audioPlayer.setFilterFactory(equalizerFactory)
        }
    }

    internal suspend fun <T> trackLoad(block: suspend () -> T): T {
        pendingLoads.incrementAndGet()
        try {
            return block()
        } finally {
            pendingLoads.decrementAndGet()
        }
    }

    internal fun scheduleLeave(job: Job) {
        idleJob?.cancel()
        idleJob = job
    }

    internal fun cancelLeave() {
        idleJob?.cancel()
        idleJob = null
    }

    private fun prepareNext() {
        // The same track comes again, and its copy already knows where the audio is.
        if (loopMode == LoopMode.SINGLE) return
        synchronized(queueLock) { queue.firstOrNull() }?.let(prepare)
    }

    private fun AudioTrack.isEnding() = !info.isStream && duration - position <= PREPARATION_TIME_MS

    /** Lavaplayer stays paused across tracks, which would leave a newly chosen track silent. */
    private fun endPause() {
        audioPlayer.isPaused = false
    }

    private fun startNextIfIdle(): Boolean {
        while (currentTrack == null) {
            val next = synchronized(queueLock) { queue.removeFirstOrNull() } ?: return false
            if (audioPlayer.startTrack(next, true)) return true
            // Another thread started something first: give the track its place back and check again,
            // in case that one already ended while this one was missing from the queue.
            synchronized(queueLock) { queue.addFirst(next) }
        }
        return false
    }

    private fun reorderQueue(reorder: (List<AudioTrack>) -> List<AudioTrack>) =
        synchronized(queueLock) {
            val reordered = reorder(queue.toList())
            queue.clear()
            queue.addAll(reordered)
        }

    /** A Lavaplayer track can only be played once, so repeating it needs a fresh copy. */
    private fun AudioTrack.copyForReplay(): AudioTrack {
        val copy = makeClone()
        copy.userData = userData
        return copy
    }

    private companion object {
        /** Enough for yt-dlp to use up both its attempts. */
        const val PREPARATION_TIME_MS = 30_000L
        val MARKER_PASSED = setOf(MarkerState.REACHED, MarkerState.BYPASSED, MarkerState.LATE)
    }
}
