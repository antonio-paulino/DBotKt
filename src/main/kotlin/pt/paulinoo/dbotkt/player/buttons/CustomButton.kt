package pt.paulinoo.dbotkt.player.buttons

import net.dv8tion.jda.api.events.interaction.component.ButtonInteractionEvent

interface CustomButton {
    val customId: String
    val requiresVoiceControl: Boolean get() = true

    suspend fun handle(event: ButtonInteractionEvent)
}
