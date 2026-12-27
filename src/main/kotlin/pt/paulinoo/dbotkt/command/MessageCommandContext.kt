package pt.paulinoo.dbotkt.command

import net.dv8tion.jda.api.entities.Guild
import net.dv8tion.jda.api.entities.Member
import net.dv8tion.jda.api.events.message.MessageReceivedEvent
import pt.paulinoo.dbotkt.ui.deleteAfter

/** A command typed in a channel after a prefix. */
class MessageCommandContext(
    private val event: MessageReceivedEvent,
    override val prefix: String,
    override val arguments: Arguments = Arguments.EMPTY,
) : CommandContext {
    override val jda get() = event.jda
    override val user get() = event.author
    override val guildOrNull: Guild get() = event.guild
    override val member: Member? get() = event.member
    override val channel get() = event.channel
    override val supportsPrivateReplies = false

    override fun defer(isPrivate: Boolean) = event.channel.sendTyping().queue()

    override fun reply(reply: Reply) {
        event.channel.sendMessage(reply.view.toMessage()).queue { sent ->
            reply.lifetime?.let { sent.deleteAfter(it) }
        }
    }
}
