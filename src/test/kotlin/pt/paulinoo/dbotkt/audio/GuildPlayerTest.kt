package pt.paulinoo.dbotkt.audio

import com.sedmelluq.discord.lavaplayer.track.AudioTrack
import com.sedmelluq.discord.lavaplayer.track.AudioTrackEndReason
import com.sedmelluq.discord.lavaplayer.track.TrackMarkerHandler.MarkerState
import pt.paulinoo.dbotkt.testing.FakeAudioPlayer
import pt.paulinoo.dbotkt.testing.FakeGuild
import pt.paulinoo.dbotkt.testing.FakeTrack
import pt.paulinoo.dbotkt.testing.silentChannel
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

class GuildPlayerTest {
    private val audio = FakeAudioPlayer()
    private val prepared = mutableListOf<AudioTrack>()
    private val player = GuildPlayer(FakeGuild().guild, silentChannel(), audio) { prepared += it }
    private val events = mutableListOf<String>()

    init {
        audio.addListener(
            TrackScheduler(
                player,
                object : TrackScheduler.Callbacks {
                    override fun trackStarted(player: GuildPlayer) = Unit

                    override fun pauseChanged(player: GuildPlayer) = Unit

                    override fun trackFailed(
                        player: GuildPlayer,
                        track: AudioTrack,
                        reason: String,
                    ) {
                        events += "failed $track"
                    }

                    override fun queueFinished(player: GuildPlayer) {
                        events += "finished"
                    }
                },
            ),
        )
    }

    private val a = FakeTrack("a")
    private val b = FakeTrack("b")
    private val c = FakeTrack("c")

    private fun queueNames() = player.queueSnapshot().map { it.toString() }

    @Test
    fun idlePlayerStartsTheFirstTrackAndQueuesTheRest() {
        assertTrue(player.enqueue(listOf(a, b, c)))
        assertSame(a, player.currentTrack)
        assertEquals(listOf<AudioTrack>(b, c), player.queueSnapshot())
    }

    @Test
    fun busyPlayerQueuesEverythingInOrder() {
        player.enqueue(listOf(a))
        assertFalse(player.enqueue(listOf(b, c)))
        assertEquals(listOf<AudioTrack>(b, c), player.queueSnapshot())
    }

    @Test
    fun finishedTrackIsFollowedByTheNextOne() {
        player.enqueue(listOf(a, b))
        audio.end(AudioTrackEndReason.FINISHED)
        assertSame(b, player.currentTrack)
        audio.end(AudioTrackEndReason.FINISHED)
        assertEquals(listOf("finished"), events)
    }

    @Test
    fun nextTrackIsPreparedShortlyBeforeTheEnd() {
        player.enqueue(listOf(a, b, c))
        val marker = checkNotNull(a.marker)
        assertEquals(150_000, marker.timecode)
        assertTrue(prepared.isEmpty())

        marker.handler.handle(MarkerState.REACHED)
        assertEquals(listOf<AudioTrack>(b), prepared)
    }

    @Test
    fun skippedTrackPreparesNothing() {
        player.enqueue(listOf(a, b, c))
        checkNotNull(a.marker).handler.handle(MarkerState.STOPPED)
        assertTrue(prepared.isEmpty())
    }

    @Test
    fun trackQueuedDuringTheLastSecondsIsPreparedAtOnce() {
        player.enqueue(listOf(a))
        a.position = 170_000
        player.enqueue(listOf(b))
        assertEquals(listOf<AudioTrack>(b), prepared)
    }

    @Test
    fun repeatingOneTrackDoesNotPrepareTheQueue() {
        player.enqueue(listOf(a, b))
        player.loopMode = LoopMode.SINGLE
        checkNotNull(a.marker).handler.handle(MarkerState.REACHED)
        assertTrue(prepared.isEmpty())
    }

    @Test
    fun skippingTheLastTrackStopsPlayback() {
        player.enqueue(listOf(a, b))
        assertTrue(player.skip())
        assertSame(b, player.currentTrack)
        assertFalse(player.skip())
        assertTrue(player.isIdle)
    }

    @Test
    fun skipToDropsTheTracksBefore() {
        player.enqueue(listOf(a, b, c))
        assertFalse(player.skipTo(5))
        assertTrue(player.skipTo(1))
        assertSame(c, player.currentTrack)
        assertTrue(player.isQueueEmpty())
    }

    @Test
    fun trackLoopReplaysACopyThatKeepsTheRequester() {
        a.userData = TrackMetadata(42)
        player.enqueue(listOf(a, b))
        player.loopMode = LoopMode.SINGLE
        audio.end(AudioTrackEndReason.FINISHED)

        val replay = player.currentTrack!!
        assertEquals("a", replay.toString())
        assertNotSame<AudioTrack>(a, replay, "Lavaplayer refuses to play the same instance twice")
        assertEquals(42, replay.requesterId)
        assertEquals(listOf("b"), queueNames())
    }

    @Test
    fun queueLoopSendsTheFinishedTrackToTheEnd() {
        player.enqueue(listOf(a, b))
        player.loopMode = LoopMode.QUEUE
        audio.end(AudioTrackEndReason.FINISHED)
        assertEquals("b", player.currentTrack.toString())
        assertEquals(listOf("a"), queueNames())
    }

    @Test
    fun loopDoesNotRetryATrackThatCannotBeLoaded() {
        player.enqueue(listOf(a))
        player.loopMode = LoopMode.SINGLE
        audio.breakCurrentTrack()
        audio.end(AudioTrackEndReason.LOAD_FAILED)
        assertEquals(1, audio.started.size)
        assertEquals(listOf("failed a", "finished"), events)
    }

    @Test
    fun loopDoesNotRetryATrackThatBrokeMidway() {
        player.enqueue(listOf(a, b))
        player.loopMode = LoopMode.QUEUE
        audio.breakCurrentTrack()
        // Lavaplayer reports FINISHED here, because the track had already started.
        audio.end(AudioTrackEndReason.FINISHED)
        assertEquals("b", player.currentTrack.toString())
        assertTrue(player.isQueueEmpty())
    }

    @Test
    fun stuckTrackIsSkipped() {
        player.enqueue(listOf(a, b))
        audio.reportStuck()
        assertSame(b, player.currentTrack)
        audio.reportStuck()
        assertEquals(listOf("failed a", "failed b", "finished"), events)
    }

    @Test
    fun changingTrackEndsAPause() {
        player.enqueue(listOf(a, b, c))
        audio.isPaused = true
        player.skip()
        assertFalse(player.isPaused)
        audio.isPaused = true
        player.skipTo(0)
        assertFalse(player.isPaused)
    }

    @Test
    fun playingAfterSkippingAPausedTrackIsNotPaused() {
        player.enqueue(listOf(a))
        audio.isPaused = true
        player.skip()
        player.enqueue(listOf(b))
        assertFalse(player.isPaused)
    }

    @Test
    fun queueingBehindAPausedTrackKeepsItPaused() {
        player.enqueue(listOf(a))
        audio.isPaused = true
        player.enqueue(listOf(b))
        assertTrue(player.isPaused)
    }

    @Test
    fun editsTheQueue() {
        player.enqueue(listOf(FakeTrack("playing"), a, b, c))
        assertTrue(player.swap(0, 2))
        assertEquals(listOf("c", "b", "a"), queueNames())
        assertFalse(player.swap(0, 3))
        player.reverseQueue()
        assertEquals(listOf("a", "b", "c"), queueNames())
        assertSame<AudioTrack?>(b, player.removeAt(1))
        assertEquals(null, player.removeAt(9))
        player.shuffleQueue()
        assertEquals(setOf("a", "c"), queueNames().toSet())
    }

    @Test
    fun concurrentAddsDoNotLoseTracks() {
        val executor = Executors.newFixedThreadPool(8)
        val start = CountDownLatch(1)
        repeat(200) { index ->
            executor.submit {
                start.await()
                player.enqueue(listOf(FakeTrack("$index")))
            }
        }
        start.countDown()
        executor.shutdown()
        assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS))
        assertEquals(199, player.queueSize(), "one track is playing and the others are queued")
    }

    @Test
    fun trackEndsAndSkipsAtTheSameTimeDoNotDeadlock() {
        player.enqueue((1..20_000).map { FakeTrack("$it") })
        val ending = thread(isDaemon = true) { repeat(5_000) { audio.end(AudioTrackEndReason.FINISHED) } }
        val skipping = thread(isDaemon = true) { repeat(5_000) { player.skip() } }
        ending.join(10_000)
        skipping.join(10_000)
        assertFalse(ending.isAlive || skipping.isAlive, "the player deadlocked")
    }
}
