package pt.paulinoo.dbotkt.interaction

import kotlinx.coroutines.CancellationException
import net.dv8tion.jda.api.events.interaction.component.GenericComponentInteractionCreateEvent
import org.slf4j.LoggerFactory
import pt.paulinoo.dbotkt.access.AccessPolicy
import pt.paulinoo.dbotkt.monitoring.BotMetrics

/** Routes button presses and menu choices to their [ComponentHandler]. */
class ComponentDispatcher(
    handlers: List<ComponentHandler>,
    private val access: AccessPolicy,
    private val metrics: BotMetrics,
) {
    private val handlers = handlers.associateBy { it.id }
    private val logger = LoggerFactory.getLogger(ComponentDispatcher::class.java)

    suspend fun handle(event: GenericComponentInteractionCreateEvent) {
        val id = event.componentId
        val handler = handlers[id.substringBefore(':')]
        val call = ComponentCall(event, id.substringAfter(':', "").ifEmpty { null })
        // Left over from an older version of the bot.
        if (handler == null) return call.rejectPrivately("This control no longer works.")

        try {
            access.denialReason(handler.access, event.user, event.guild, event.member)?.let { return call.rejectPrivately(it) }
            handler.handle(call)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            metrics.errorOccurred()
            logger.error("Component '{}' failed", id, e)
            call.rejectPrivately("This control could not be completed. Please try again.")
        }
    }
}
