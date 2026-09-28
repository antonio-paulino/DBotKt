package pt.paulinoo.dbotkt.player.buttons

import net.dv8tion.jda.api.events.interaction.component.ButtonInteractionEvent
import pt.paulinoo.dbotkt.embed.Embed
import pt.paulinoo.dbotkt.embed.EmbedLevel
import pt.paulinoo.dbotkt.player.audio.AudioManager
import java.util.concurrent.TimeUnit

class VolumeUpButton(private val audioManager: AudioManager) : CustomButton {
    override val customId: String = "volume_up_button"

    override suspend fun handle(event: ButtonInteractionEvent) {
        val guild =
            event.guild ?: run {
                event.reply("This command can only be used in a guild.").setEphemeral(true).queue()
                return
            }
        val textChannel = event.channel
        val player = audioManager.getGuildPlayer(guild)

        if (player == null) {
            event.reply("There is no active player in this server.").setEphemeral(true).queue()
            return
        }

        val newVolume = (player.player.volume + 10).coerceAtMost(200)
        val result = audioManager.setVolume(textChannel, guild, newVolume)
        if (!event.acknowledge(result)) return

        val embed =
            Embed.create(
                EmbedLevel.INFO,
                "Volume is now $newVolume%.",
            ).build()

        event.channel.sendMessageEmbeds(embed).queue { message ->
            message.delete().queueAfter(10, TimeUnit.SECONDS)
        }
    }
}
