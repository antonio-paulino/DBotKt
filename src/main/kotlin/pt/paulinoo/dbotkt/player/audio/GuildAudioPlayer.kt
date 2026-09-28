package pt.paulinoo.dbotkt.player.audio

import com.sedmelluq.discord.lavaplayer.filter.equalizer.EqualizerFactory
import com.sedmelluq.discord.lavaplayer.player.AudioPlayer
import com.sedmelluq.discord.lavaplayer.track.AudioTrack

enum class LoopMode { NONE, SINGLE, QUEUE }

class GuildAudioPlayer(val player: AudioPlayer) {
    private val queue: ArrayDeque<AudioTrack> = ArrayDeque()
    private val queueLock = Any()

    val isPaused: Boolean get() = player.isPaused

    @Volatile
    var loopMode: LoopMode = LoopMode.NONE

    val equalizerFactory: EqualizerFactory = EqualizerFactory()

    @Volatile
    var equalizerPreset: EqualizerPreset = EqualizerPreset.FLAT

    var scheduler: TrackScheduler? = null

    fun clearQueue() = synchronized(queueLock) { queue.clear() }

    fun addTrack(track: AudioTrack) = synchronized(queueLock) { queue.addLast(track) }

    fun addTracks(tracks: Collection<AudioTrack>) = synchronized(queueLock) { queue.addAll(tracks) }

    /** Starts the first track when idle, otherwise appends every track in its original order. */
    fun startOrQueue(tracks: List<AudioTrack>): Boolean =
        synchronized(queueLock) {
            val first = tracks.firstOrNull() ?: return@synchronized false
            val started = player.startTrack(first, true)
            queue.addAll(if (started) tracks.drop(1) else tracks)
            started
        }

    fun queueSnapshot(): List<AudioTrack> = synchronized(queueLock) { queue.toList() }

    fun queueSize(): Int = synchronized(queueLock) { queue.size }

    fun isQueueEmpty(): Boolean = synchronized(queueLock) { queue.isEmpty() }

    fun playNext(): AudioTrack? =
        synchronized(queueLock) {
            val next = queue.removeFirstOrNull() ?: return@synchronized null
            player.playTrack(next)
            next
        }

    fun skipToAndPlay(index: Int): AudioTrack? =
        synchronized(queueLock) {
            if (index !in queue.indices) return@synchronized null
            repeat(index) { queue.removeFirst() }
            val selected = queue.removeFirst()
            player.playTrack(selected)
            selected
        }

    fun removeAt(index: Int): AudioTrack? =
        synchronized(queueLock) {
            if (index !in queue.indices) return@synchronized null
            queue.removeAt(index)
        }

    fun swap(
        firstIndex: Int,
        secondIndex: Int,
    ): Boolean =
        synchronized(queueLock) {
            if (firstIndex !in queue.indices || secondIndex !in queue.indices) return@synchronized false
            val temporary = queue[firstIndex]
            queue[firstIndex] = queue[secondIndex]
            queue[secondIndex] = temporary
            true
        }

    fun shuffleQueue() =
        synchronized(queueLock) {
            val reordered = queue.shuffled()
            queue.clear()
            queue.addAll(reordered)
        }

    fun reverseQueue() =
        synchronized(queueLock) {
            val reordered = queue.reversed()
            queue.clear()
            queue.addAll(reordered)
        }

    fun playNextAfter(finishedTrack: AudioTrack): Boolean =
        synchronized(queueLock) {
            when (loopMode) {
                LoopMode.SINGLE -> {
                    player.startTrack(finishedTrack.copyForReplay(), false)
                    return@synchronized true
                }
                LoopMode.QUEUE -> queue.addLast(finishedTrack.copyForReplay())
                LoopMode.NONE -> Unit
            }
            val next = queue.removeFirstOrNull() ?: return@synchronized false
            player.startTrack(next, false)
            true
        }

    private fun AudioTrack.copyForReplay(): AudioTrack {
        val copy = makeClone()
        copy.userData = userData
        return copy
    }
}
