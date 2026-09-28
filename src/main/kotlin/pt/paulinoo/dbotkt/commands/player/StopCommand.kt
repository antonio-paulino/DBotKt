package pt.paulinoo.dbotkt.commands.player

import net.dv8tion.jda.api.events.message.MessageReceivedEvent
import pt.paulinoo.dbotkt.commands.Command
import pt.paulinoo.dbotkt.player.audio.AudioManager

class StopCommand(
    private val audioCommandManager: AudioManager,
) : Command {
    override val name: String = "stop"
    override val requiresVoiceControl: Boolean = true

    override suspend fun execute(
        event: MessageReceivedEvent,
        args: List<String>,
    ) {
        val guild = event.guild
        val textChannel = event.channel
        val result = audioCommandManager.stop(textChannel, guild)
        replyWithAudioResult(event, result, "The current playback has been stopped.")
    }
}
