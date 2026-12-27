package pt.paulinoo.dbotkt.command

import net.dv8tion.jda.api.entities.Guild
import net.dv8tion.jda.api.entities.Member
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent
import java.util.concurrent.TimeUnit
import kotlin.time.Duration

/** A command run from Discord's own slash command picker. */
class SlashCommandContext(
    private val event: SlashCommandInteractionEvent,
    override val prefix: String,
    override val arguments: Arguments,
) : CommandContext {
    override val jda get() = event.jda
    override val user get() = event.user
    override val guildOrNull: Guild? get() = event.guild
    override val member: Member? get() = event.member
    override val channel get() = event.messageChannel
    override val supportsPrivateReplies = true

    private var deferredPrivately = false

    override fun defer(isPrivate: Boolean) {
        deferredPrivately = isPrivate
        event.deferReply(isPrivate).queue()
    }

    override fun reply(reply: Reply) {
        // Whether a deferred answer is private was fixed when deferring.
        val isPrivate = if (event.isAcknowledged) deferredPrivately else reply.isPrivate
        // Only the caller sees a private answer and can dismiss it, so it needs no cleanup.
        val lifetime = reply.lifetime.takeUnless { isPrivate }
        val message = reply.view.toMessage()
        if (event.isAcknowledged) {
            event.hook.sendMessage(message).queue { deleteOriginalAfter(lifetime) }
        } else {
            event.reply(message).setEphemeral(isPrivate).queue { deleteOriginalAfter(lifetime) }
        }
    }

    private fun deleteOriginalAfter(lifetime: Duration?) {
        if (lifetime == null) return
        event.hook.deleteOriginal().queueAfter(lifetime.inWholeMilliseconds, TimeUnit.MILLISECONDS, null) {
            // Someone already deleted it.
        }
    }
}
