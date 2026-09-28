package pt.paulinoo.dbotkt.player.buttons

import net.dv8tion.jda.api.events.interaction.component.ButtonInteractionEvent
import pt.paulinoo.dbotkt.player.audio.AudioActionResult

internal fun ButtonInteractionEvent.acknowledge(result: AudioActionResult): Boolean {
    if (result == AudioActionResult.SUCCESS) {
        deferEdit().queue()
        return true
    }

    val message =
        when (result) {
            AudioActionResult.NO_PLAYER -> "There is no active player in this server."
            AudioActionResult.NOTHING_PLAYING -> "Nothing is currently playing."
            AudioActionResult.EMPTY_QUEUE -> "The queue is empty."
            AudioActionResult.INVALID_POSITION -> "That queue position is not valid."
            AudioActionResult.SUCCESS -> error("Handled above")
        }
    reply(message).setEphemeral(true).queue()
    return false
}
