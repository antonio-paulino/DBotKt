package pt.paulinoo.dbotkt.audio

import com.sedmelluq.discord.lavaplayer.format.StandardAudioDataFormats
import com.sedmelluq.discord.lavaplayer.player.AudioPlayer
import com.sedmelluq.discord.lavaplayer.track.playback.MutableAudioFrame
import net.dv8tion.jda.api.audio.AudioSendHandler
import java.nio.ByteBuffer

/**
 * Hands Lavaplayer's Opus frames to JDA. One buffer is reused for every frame, so playback
 * allocates nothing here; JDA copies the data out before it asks for the next frame.
 */
class OpusSendHandler(private val player: AudioPlayer) : AudioSendHandler {
    private val buffer = ByteBuffer.allocate(StandardAudioDataFormats.DISCORD_OPUS.maximumChunkSize())
    private val frame = MutableAudioFrame(buffer)

    override fun canProvide(): Boolean = player.provide(frame)

    override fun provide20MsAudio(): ByteBuffer = buffer.flip()

    override fun isOpus(): Boolean = true
}
