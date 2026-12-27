package pt.paulinoo.dbotkt.audio

import com.github.topi314.lavasrc.mirror.DefaultMirroringAudioTrackResolver
import com.github.topi314.lavasrc.mirror.MirroringAudioTrack
import com.github.topi314.lavasrc.mirror.MirroringAudioTrackResolver
import com.sedmelluq.discord.lavaplayer.track.AudioItem
import com.sedmelluq.discord.lavaplayer.track.AudioPlaylist
import com.sedmelluq.discord.lavaplayer.track.AudioTrack
import org.slf4j.LoggerFactory
import java.util.Collections
import java.util.WeakHashMap
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.FutureTask

/**
 * Does the slow part of starting a track, finding its audio, before its turn comes.
 *
 * It also finds the YouTube version of Spotify tracks, because that search is part of the same wait.
 */
class TrackPreparer internal constructor(
    private val executor: Executor,
    private val resolver: MirroringAudioTrackResolver,
) : MirroringAudioTrackResolver {
    constructor() : this(
        Executors.newFixedThreadPool(MAX_PARALLEL) { Thread(it, "track-preparer").apply { isDaemon = true } },
        DefaultMirroringAudioTrackResolver(null),
    )

    /** Weak, so that tracks removed from a queue are forgotten. */
    private val mirrors = Collections.synchronizedMap(WeakHashMap<AudioTrack, Preparation<AudioItem>>())

    /** Returns at once; the work is done in the background. Preparing a track again does nothing. */
    fun prepare(track: AudioTrack) {
        when (track) {
            is YtdlpTrack -> track.prepare(executor)
            is MirroringAudioTrack -> prepareMirror(track)
        }
    }

    /** Called when a Spotify track starts. */
    override fun apply(track: MirroringAudioTrack): AudioItem {
        val prepared = mirrors.remove(track) ?: return resolver.apply(track)
        return try {
            prepared.await()
        } catch (e: RuntimeException) {
            logger.debug("Preparing '{}' failed, searching again", track.info.title, e)
            resolver.apply(track)
        }
    }

    private fun prepareMirror(track: MirroringAudioTrack) {
        val preparation =
            Preparation {
                val found = resolver.apply(track)
                (if (found is AudioPlaylist) found.tracks.firstOrNull() else found as? AudioTrack)?.let(::prepare)
                found
            }
        if (mirrors.putIfAbsent(track, preparation) == null) executor.execute(preparation::start)
    }

    private companion object {
        const val MAX_PARALLEL = 4
        val logger = LoggerFactory.getLogger(TrackPreparer::class.java)
    }
}

/** Work that may be started early in the background, and is done at the latest when its result is needed. */
internal class Preparation<T>(work: () -> T) {
    private val task = FutureTask(work)

    fun start() = task.run()

    /** Starts the work here if nothing did yet, and otherwise waits for it. Throws what the work threw. */
    fun await(): T {
        task.run()
        try {
            return task.get()
        } catch (e: ExecutionException) {
            throw e.cause ?: e
        }
    }
}
