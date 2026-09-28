package pt.paulinoo.dbotkt.player.buttons

import net.dv8tion.jda.api.events.interaction.component.ButtonInteractionEvent
import org.slf4j.LoggerFactory
import pt.paulinoo.dbotkt.metrics.BotMetrics
import pt.paulinoo.dbotkt.player.VoiceAccess

class ButtonHandler(private val buttons: List<CustomButton>) {
    private val handlers = buttons.associateBy { it.customId }
    private val logger = LoggerFactory.getLogger(ButtonHandler::class.java)

    suspend fun handle(event: ButtonInteractionEvent) {
        val handler = handlers[event.componentId]
        if (handler == null) return

        if (handler.requiresVoiceControl) {
            val guild = event.guild
            val reason =
                if (guild == null) {
                    "This control can only be used in a server."
                } else {
                    VoiceAccess.denialReason(guild, event.member)
                }
            if (reason != null) {
                event.reply(reason).setEphemeral(true).queue()
                return
            }
        }

        try {
            handler.handle(event)
        } catch (e: Exception) {
            BotMetrics.errorOccurred()
            logger.error("Button '${handler.customId}' failed", e)
            if (!event.isAcknowledged) {
                event.reply("This control could not be completed. Please try again.").setEphemeral(true).queue()
            } else {
                event.hook.sendMessage("This control could not be completed. Please try again.").setEphemeral(true).queue()
            }
        }
    }
}
