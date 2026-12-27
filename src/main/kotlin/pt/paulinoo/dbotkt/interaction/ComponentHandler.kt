package pt.paulinoo.dbotkt.interaction

import net.dv8tion.jda.api.events.interaction.component.GenericComponentInteractionCreateEvent
import net.dv8tion.jda.api.events.interaction.component.StringSelectInteractionEvent
import pt.paulinoo.dbotkt.access.Access

/** Reacts to one kind of button or menu. */
class ComponentHandler(
    /** The part of the component id before any colon; see [pt.paulinoo.dbotkt.ui.ComponentIds]. */
    val id: String,
    val access: Access,
    val handle: suspend (ComponentCall) -> Unit,
)

/** One use of a component. */
class ComponentCall(
    val event: GenericComponentInteractionCreateEvent,
    /** The part of the component id after the colon, if any. */
    private val argument: String?,
) {
    /** The page a page button leads to. */
    val page: Int get() = argument?.toIntOrNull() ?: 0

    /** The chosen value of a menu. */
    val selection: String? get() = (event as? StringSelectInteractionEvent)?.values?.firstOrNull()

    fun rejectPrivately(message: String) {
        if (event.isAcknowledged) {
            event.hook.sendMessage(message).setEphemeral(true).queue()
        } else {
            event.reply(message).setEphemeral(true).queue()
        }
    }
}
