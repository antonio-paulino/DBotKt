package pt.paulinoo.dbotkt.commands.slash

import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent
import org.slf4j.LoggerFactory
import pt.paulinoo.dbotkt.metrics.BotMetrics

class SlashCommandHandler(val commands: List<SlashCommand>) {
    private val commandMap = commands.associateBy { it.name }
    private val logger = LoggerFactory.getLogger(SlashCommandHandler::class.java)

    suspend fun handle(event: SlashCommandInteractionEvent) {
        val command = commandMap[event.name] ?: return
        BotMetrics.commandExecuted()
        try {
            command.execute(event)
        } catch (e: Exception) {
            BotMetrics.errorOccurred()
            logger.error("Slash command '${command.name}' failed", e)
            if (!event.isAcknowledged) {
                event.reply("The command could not be completed. Please try again.").setEphemeral(true).queue()
            } else {
                event.hook.sendMessage("The command could not be completed. Please try again.").setEphemeral(true).queue()
            }
        }
    }
}
