package pt.paulinoo.dbotkt.audio

import com.sedmelluq.discord.lavaplayer.player.AudioLoadResultHandler
import com.sedmelluq.discord.lavaplayer.tools.FriendlyException
import com.sedmelluq.discord.lavaplayer.track.AudioTrack
import com.sedmelluq.discord.lavaplayer.track.AudioTrackEndReason
import com.sedmelluq.discord.lavaplayer.track.BasicAudioPlaylist
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import net.dv8tion.jda.api.entities.channel.middleman.AudioChannel
import pt.paulinoo.dbotkt.monitoring.BotMetrics
import pt.paulinoo.dbotkt.settings.GuildSettingsStore
import pt.paulinoo.dbotkt.testing.FakeGuild
import pt.paulinoo.dbotkt.testing.FakePlayerManager
import pt.paulinoo.dbotkt.testing.FakeTrack
import pt.paulinoo.dbotkt.testing.silentChannel
import pt.paulinoo.dbotkt.testing.stub
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class MusicServiceTest {
    private val directory = Files.createTempDirectory("music-service")
    private val settings = GuildSettingsStore(directory.resolve("settings.json"))
    private val metrics = BotMetrics()
    private val manager = FakePlayerManager()
    private val discord = FakeGuild()
    private val events = CopyOnWriteArrayList<String>()
    private val scope = CoroutineScope(Dispatchers.Default)
    private val recorder =
        object : PlayerListener {
            override fun onQueueFinished(
                player: GuildPlayer,
                idleTimeout: Duration,
            ) {
                events += "finished"
            }

            override fun onIdleTimeout(
                player: GuildPlayer,
                idleTimeout: Duration,
            ) {
                events += "idle"
            }

            override fun onPlayerClosed(player: GuildPlayer) {
                events += "closed"
            }
        }
    private val service = MusicService(manager, settings, metrics, listOf(recorder), scope, idleTimeout = 100.milliseconds)

    @AfterTest
    fun cleanUp() {
        scope.cancel()
        directory.toFile().deleteRecursively()
    }

    private suspend fun play(input: String) =
        service.play(
            discord.guild,
            silentChannel(),
            stub<AudioChannel>(),
            TrackQuery.parse(input),
            requesterId = 7,
        )

    private fun answerWithPlaylist(vararg names: String) {
        manager.onLoad = { _, handler ->
            handler.playlistLoaded(BasicAudioPlaylist("list", names.map { FakeTrack(it) }, null, false))
        }
    }

    @Test
    fun searchPlaysOnlyTheFirstResult() =
        runBlocking {
            answerWithPlaylist("a", "b", "c")
            val result = assertIs<LoadResult.Started>(play("some words"))
            assertEquals("a", result.track.toString())
            assertEquals(7, result.track.requesterId)
            assertTrue(service.player(1)!!.isQueueEmpty())
            assertEquals(1, metrics.snapshot().tracksPlayed)
        }

    @Test
    fun playlistLinkQueuesEverything() =
        runBlocking {
            answerWithPlaylist("a", "b", "c")
            assertEquals(LoadResult.PlaylistQueued("list", 3), play("https://example.com/list"))
            assertEquals(2, service.player(1)!!.queueSize())
        }

    @Test
    fun linkToAVideoInAPlaylistStartsWithThatVideo() =
        runBlocking {
            val tracks = listOf<AudioTrack>(FakeTrack("a"), FakeTrack("b"), FakeTrack("c"))
            manager.onLoad = { _, handler -> handler.playlistLoaded(BasicAudioPlaylist("list", tracks, tracks[1], false)) }
            play("https://example.com/list")
            assertEquals(listOf("b", "a", "c"), manager.player.started.map { "$it" } + service.player(1)!!.queueSnapshot().map { "$it" })
        }

    @Test
    fun failedFirstLookupLeavesTheVoiceChannel() =
        runBlocking {
            manager.onLoad = { _, handler -> handler.loadFailed(FriendlyException("no", FriendlyException.Severity.COMMON, null)) }
            assertEquals(LoadResult.Failed("no"), play("x"))
            assertNull(service.player(1))
            assertFalse(discord.connected)
        }

    @Test
    fun failedLookupDoesNotCancelTheOneAfterIt() =
        runBlocking {
            val pending = mutableListOf<AudioLoadResultHandler>()
            manager.onLoad = { _, handler -> pending += handler }
            val first = async { play("bad") }
            val second = async { play("good") }
            withTimeout(2.seconds) { while (pending.size < 2) delay(1.milliseconds) }

            pending[0].noMatches()
            assertEquals(LoadResult.NoMatches, first.await())
            assertNotNull(service.player(1), "another lookup is still running")
            pending[1].trackLoaded(FakeTrack("good"))
            assertIs<LoadResult.Started>(second.await())
            assertTrue(discord.connected)
        }

    @Test
    fun stoppingDuringALookupDiscardsItsResult() =
        runBlocking {
            val pending = mutableListOf<AudioLoadResultHandler>()
            manager.onLoad = { _, handler -> pending += handler }
            val lookup = async { play("slow") }
            withTimeout(2.seconds) { while (pending.isEmpty()) delay(1.milliseconds) }

            assertEquals(ActionResult.SUCCESS, service.stop(discord.guild))
            pending[0].trackLoaded(FakeTrack("late"))
            assertEquals(LoadResult.Cancelled, lookup.await())
            assertTrue(manager.player.started.isEmpty())
        }

    @Test
    fun reconnectsWhenAnEarlierDisconnectFinishesDuringTheLookup() =
        runBlocking {
            // JDA disconnects in the background, so right after a stop the old connection still looks alive.
            discord.connected = true
            manager.onLoad = { _, handler ->
                discord.connected = false
                handler.trackLoaded(FakeTrack("a"))
            }
            play("a")
            assertTrue(discord.connected)
        }

    @Test
    fun requestsTheConnectionOnceWhenTheLookupFinishesFirst() =
        runBlocking {
            discord.connectsImmediately = false
            manager.onLoad = { _, handler -> handler.trackLoaded(FakeTrack("a")) }
            play("a")
            assertEquals(1, discord.connectionRequests)
        }

    @Test
    fun leavesAfterTheIdleTimeout() =
        runBlocking {
            manager.onLoad = { _, handler -> handler.trackLoaded(FakeTrack("a")) }
            play("a")
            manager.player.end(AudioTrackEndReason.FINISHED)
            withTimeout(5.seconds) { while ("closed" !in events) delay(5.milliseconds) }
            assertEquals(listOf("finished", "idle", "closed"), events.toList())
            assertFalse(discord.connected)
        }

    @Test
    fun playingAgainCancelsTheIdleTimeout() =
        runBlocking {
            manager.onLoad = { _, handler -> handler.trackLoaded(FakeTrack("a")) }
            play("a")
            manager.player.end(AudioTrackEndReason.FINISHED)
            play("b")
            delay(300.milliseconds)
            assertEquals(listOf("finished"), events.toList())
            assertNotNull(service.player(1)?.currentTrack)
        }

    @Test
    fun restoresAndRemembersSoundSettings() =
        runBlocking {
            settings.update(1) { it.copy(volume = 55, equalizer = EqualizerPreset.ROCK) }
            manager.onLoad = { _, handler -> handler.trackLoaded(FakeTrack("a")) }
            play("a")
            assertEquals(55, service.player(1)!!.volume)
            assertEquals(EqualizerPreset.ROCK, service.player(1)!!.equalizer)

            service.setVolume(1, 80)
            service.setEqualizer(1, EqualizerPreset.JAZZ)
            assertEquals(80, settings.get(1).volume)
            assertEquals(EqualizerPreset.JAZZ, settings.get(1).equalizer)
        }

    @Test
    fun seeksOnlyInsideSeekableTracks() =
        runBlocking {
            assertEquals(ActionResult.NO_PLAYER, service.seek(1, 1.seconds))
            manager.onLoad = { _, handler -> handler.trackLoaded(FakeTrack("a", length = 60_000)) }
            play("a")
            assertEquals(ActionResult.SUCCESS, service.seek(1, 30.seconds))
            assertEquals(30_000, service.player(1)!!.currentTrack!!.position)
            assertEquals(ActionResult.INVALID_TIME, service.seek(1, 60.seconds))

            manager.onLoad = { _, handler -> handler.trackLoaded(FakeTrack("live", length = Long.MAX_VALUE, stream = true)) }
            play("live")
            service.skip(1)
            assertEquals(ActionResult.NOT_SEEKABLE, service.seek(1, 1.seconds))
        }

    @Test
    fun liveStreamsDoNotOverflowTheQueueDuration() {
        val live = FakeTrack("live", length = Long.MAX_VALUE, stream = true)
        assertEquals(1_000, listOf(live, live, FakeTrack("a", length = 1_000)).totalDurationMs())
    }
}
