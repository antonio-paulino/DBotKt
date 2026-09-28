package pt.paulinoo.dbotkt.commands.player

import net.dv8tion.jda.api.events.message.MessageReceivedEvent
import pt.paulinoo.dbotkt.commands.Command
import pt.paulinoo.dbotkt.player.audio.AudioManager

class ShuffleCommand(
    private val audioCommandManager: AudioManager,
) : Command {
    override val name: String = "shuffle"
    override val requiresVoiceControl: Boolean = true

    override suspend fun execute(
        event: MessageReceivedEvent,
        args: List<String>,
    ) {
        val guild = event.guild
        val textChannel = event.channel
        val result = audioCommandManager.shuffle(textChannel, guild)
        replyWithAudioResult(event, result, "Queue shuffled.")
    }
}
