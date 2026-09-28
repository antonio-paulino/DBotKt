package pt.paulinoo.dbotkt.commands.player

import net.dv8tion.jda.api.events.message.MessageReceivedEvent
import pt.paulinoo.dbotkt.commands.Command
import pt.paulinoo.dbotkt.embed.Embed
import pt.paulinoo.dbotkt.embed.EmbedLevel
import pt.paulinoo.dbotkt.player.audio.AudioManager
import java.util.concurrent.TimeUnit

class SkipToCommand(
    private val audioCommandManager: AudioManager,
) : Command {
    override val name: String = "skipto"
    override val requiresVoiceControl: Boolean = true

    override suspend fun execute(
        event: MessageReceivedEvent,
        args: List<String>,
    ) {
        if (args.isEmpty()) {
            val embed =
                Embed.create(
                    level = EmbedLevel.WARNING,
                    title = "Invalid Usage",
                    description = "Usage: `${event.guild.selfMember.effectiveName} skipto <track number>`",
                ).build()
            event.channel.sendMessageEmbeds(embed).queue { message ->
                message.delete().queueAfter(10, TimeUnit.SECONDS)
            }
            return
        }

        val trackNumber = args.firstOrNull()?.toIntOrNull()
        if (trackNumber == null || trackNumber < 1) {
            val embed =
                Embed.create(
                    level = EmbedLevel.ERROR,
                    title = "Invalid Track Number",
                    description = "Please provide a valid track number.",
                )
            event.channel.sendMessageEmbeds(embed.build()).queue { message ->
                message.delete().queueAfter(10, TimeUnit.SECONDS)
            }
            return
        }

        val guild = event.guild
        val textChannel = event.channel
        val result = audioCommandManager.skipTo(textChannel, guild, trackNumber - 1)
        replyWithAudioResult(event, result, "Skipped to track number $trackNumber.")
    }
}
