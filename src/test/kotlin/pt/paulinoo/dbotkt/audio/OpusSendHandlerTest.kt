package pt.paulinoo.dbotkt.audio

import com.sedmelluq.discord.lavaplayer.player.AudioPlayer
import com.sedmelluq.discord.lavaplayer.track.playback.MutableAudioFrame
import pt.paulinoo.dbotkt.testing.stub
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OpusSendHandlerTest {
    @Test
    fun reusedBufferDeliversEveryFrameIntact() {
        // Frames differ in size, and one is skipped by the reader, as happens when JDA drops a packet.
        val frames = listOf(120, 40, 960, 1, 300).map { size -> ByteArray(size) { (it + size).toByte() } }
        val remaining = ArrayDeque(frames)
        val player =
            stub<AudioPlayer> { method, args ->
                if (method == "provide") {
                    val next = remaining.removeFirstOrNull()
                    if (next != null) (args.first() as MutableAudioFrame).store(next, 0, next.size)
                    next != null
                } else {
                    null
                }
            }
        val handler = OpusSendHandler(player)

        frames.forEachIndexed { index, expected ->
            assertTrue(handler.canProvide())
            if (index != 1) {
                val buffer = handler.provide20MsAudio()
                assertContentEquals(expected, ByteArray(buffer.remaining()).also(buffer::get))
            }
        }
        assertFalse(handler.canProvide())
    }
}
