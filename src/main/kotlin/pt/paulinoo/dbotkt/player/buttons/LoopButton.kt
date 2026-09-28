package pt.paulinoo.dbotkt.player.buttons

import net.dv8tion.jda.api.events.interaction.component.ButtonInteractionEvent
import pt.paulinoo.dbotkt.player.audio.AudioManager

class LoopButton(private val audioManager: AudioManager) : CustomButton {
    override val customId: String = "loop_button"

    override suspend fun handle(event: ButtonInteractionEvent) {
        val guild =
            event.guild ?: run {
                event.reply("This command can only be used in a guild.").setEphemeral(true).queue()
                return
            }
        val result = audioManager.toggleLoop(event.channel, guild)
        if (!event.acknowledge(result)) return
    }
}
