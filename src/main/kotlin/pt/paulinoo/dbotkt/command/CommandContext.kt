package pt.paulinoo.dbotkt.command

import net.dv8tion.jda.api.JDA
import net.dv8tion.jda.api.entities.Guild
import net.dv8tion.jda.api.entities.Member
import net.dv8tion.jda.api.entities.User
import net.dv8tion.jda.api.entities.channel.middleman.MessageChannel
import pt.paulinoo.dbotkt.ui.EmbedLevel
import pt.paulinoo.dbotkt.ui.Embeds
import pt.paulinoo.dbotkt.ui.View
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** One command call, independent of whether it came from a message or a slash command. */
interface CommandContext {
    val jda: JDA
    val user: User
    val guildOrNull: Guild?
    val member: Member?
    val channel: MessageChannel
    val arguments: Arguments

    /** The prefix to show when mentioning other commands. */
    val prefix: String

    /** Whether [Reply.isPrivate] can be honoured, so that only the caller sees the answer. */
    val supportsPrivateReplies: Boolean

    /** The server the command ran in. Always present for commands that are `guildOnly`. */
    val guild: Guild get() = checkNotNull(guildOrNull) { "This command needs a server" }

    /** Tells Discord that the answer will take a while. Call it before anything slow. */
    fun defer(isPrivate: Boolean = false)

    fun reply(reply: Reply)
}

data class Reply(
    val view: View,
    /** Deletes the answer after this long; null keeps it. */
    val lifetime: Duration? = null,
    val isPrivate: Boolean = false,
)

private val SHORT_LIFETIME = 10.seconds

/** Answers with a short confirmation that removes itself. */
fun CommandContext.confirm(message: String) = reply(Reply(View(Embeds.message(EmbedLevel.INFO, message)), SHORT_LIFETIME))

/** Tells the caller, privately where possible, that the command was not carried out. */
fun CommandContext.reject(
    message: String,
    level: EmbedLevel = EmbedLevel.WARNING,
) = reply(Reply(View(Embeds.message(level, message)), SHORT_LIFETIME, isPrivate = true))
