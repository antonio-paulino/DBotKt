package pt.paulinoo.dbotkt.command.help

import pt.paulinoo.dbotkt.access.AccessPolicy
import pt.paulinoo.dbotkt.command.Command
import pt.paulinoo.dbotkt.command.CommandCategory
import pt.paulinoo.dbotkt.command.CommandContext
import pt.paulinoo.dbotkt.command.CommandSpec
import pt.paulinoo.dbotkt.command.Reply

class HelpCommand(
    private val access: AccessPolicy,
    private val pages: () -> HelpPages,
) : Command {
    override val spec =
        CommandSpec(
            name = "help",
            description = "Show what the bot can do",
            category = CommandCategory.SERVER,
            guildOnly = false,
        )

    override suspend fun execute(context: CommandContext) {
        // Admin commands are only listed where nobody else can read them.
        val includeAdmin = context.supportsPrivateReplies && access.isBotAdmin(context.user)
        context.reply(Reply(pages().render(0, context.prefix, includeAdmin), isPrivate = true))
    }
}
