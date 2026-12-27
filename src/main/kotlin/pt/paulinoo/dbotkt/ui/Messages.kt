package pt.paulinoo.dbotkt.ui

import net.dv8tion.jda.api.entities.Message
import net.dv8tion.jda.api.entities.MessageEmbed
import net.dv8tion.jda.api.entities.channel.middleman.MessageChannel
import net.dv8tion.jda.api.exceptions.ErrorHandler
import net.dv8tion.jda.api.exceptions.InsufficientPermissionException
import net.dv8tion.jda.api.requests.ErrorResponse
import org.slf4j.LoggerFactory
import java.util.concurrent.TimeUnit
import kotlin.time.Duration

private val logger = LoggerFactory.getLogger("pt.paulinoo.dbotkt.ui.Messages")

/** Deletes the message later, accepting that someone may have deleted it first. */
fun Message.deleteAfter(delay: Duration) {
    delete().queueAfter(
        delay.inWholeMilliseconds,
        TimeUnit.MILLISECONDS,
        null,
        ErrorHandler().ignore(ErrorResponse.UNKNOWN_MESSAGE),
    )
}

/**
 * Sends a notice that removes itself. It is best effort: these are sent from audio callbacks,
 * which must keep going when the bot is not allowed to write in the channel.
 */
fun MessageChannel.sendTransient(
    embed: MessageEmbed,
    lifetime: Duration,
) {
    try {
        sendMessageEmbeds(embed).queue { it.deleteAfter(lifetime) }
    } catch (e: InsufficientPermissionException) {
        logger.warn("Cannot send a notice in channel {}: missing {}", id, e.permission)
    }
}
