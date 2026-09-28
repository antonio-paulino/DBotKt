package pt.paulinoo.dbotkt.player.audio

import com.sedmelluq.discord.lavaplayer.player.AudioPlayer
import com.sedmelluq.discord.lavaplayer.track.AudioTrack
import java.lang.reflect.Proxy
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

class GuildAudioPlayerTest {
    @Test
    fun busyPlayerQueuesWholePlaylistInOriginalOrder() {
        val player = GuildAudioPlayer(audioPlayer(startsTrack = false))
        val tracks = listOf(track("a"), track("b"), track("c"))

        assertTrue(!player.startOrQueue(tracks))
        assertEquals(tracks, player.queueSnapshot())
    }

    @Test
    fun idlePlayerStartsFirstAndQueuesRemainder() {
        val player = GuildAudioPlayer(audioPlayer(startsTrack = true))
        val tracks = listOf(track("a"), track("b"), track("c"))

        assertTrue(player.startOrQueue(tracks))
        assertEquals(tracks.drop(1), player.queueSnapshot())
    }

    @Test
    fun reverseAndShuffleKeepTheSharedQueueUsable() {
        val player = GuildAudioPlayer(audioPlayer(startsTrack = false))
        val first = track("a")
        val second = track("b")
        val third = track("c")
        player.addTracks(listOf(first, second, third))

        player.reverseQueue()
        assertSame(third, player.playNext())
        player.shuffleQueue()
        assertEquals(setOf(first, second), player.queueSnapshot().toSet())
    }

    @Test
    fun concurrentAddsDoNotLoseTracks() {
        val player = GuildAudioPlayer(audioPlayer(startsTrack = false))
        val executor = Executors.newFixedThreadPool(8)
        val start = CountDownLatch(1)
        val tasks = 200
        repeat(tasks) { index ->
            executor.submit {
                start.await()
                player.addTrack(track(index.toString()))
            }
        }

        start.countDown()
        executor.shutdown()
        assertTrue(executor.awaitTermination(5, java.util.concurrent.TimeUnit.SECONDS))
        assertEquals(tasks, player.queueSize())
    }

    private fun audioPlayer(startsTrack: Boolean): AudioPlayer =
        proxy(AudioPlayer::class.java) { methodName ->
            when (methodName) {
                "startTrack" -> startsTrack
                "getVolume" -> 100
                "isPaused" -> false
                else -> null
            }
        }

    private fun track(name: String): AudioTrack =
        proxy(AudioTrack::class.java) { methodName ->
            when (methodName) {
                "toString" -> name
                else -> null
            }
        }

    @Suppress("UNCHECKED_CAST")
    private fun <T> proxy(
        type: Class<T>,
        answer: (String) -> Any?,
    ): T =
        Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { proxy, method, args ->
            when (method.name) {
                "equals" -> proxy === args?.firstOrNull()
                "hashCode" -> System.identityHashCode(proxy)
                else -> answer(method.name)
            }
        } as T
}
