package pt.paulinoo.dbotkt.commands

import net.dv8tion.jda.api.events.message.MessageReceivedEvent

interface Command {
    val name: String
    val requiresVoiceControl: Boolean get() = false

    suspend fun execute(
        event: MessageReceivedEvent,
        args: List<String>,
    )
}
