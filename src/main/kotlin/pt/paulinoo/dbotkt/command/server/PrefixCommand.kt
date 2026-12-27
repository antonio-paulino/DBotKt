package pt.paulinoo.dbotkt.command.server

import pt.paulinoo.dbotkt.access.Access
import pt.paulinoo.dbotkt.command.Command
import pt.paulinoo.dbotkt.command.CommandCategory
import pt.paulinoo.dbotkt.command.CommandContext
import pt.paulinoo.dbotkt.command.CommandOption
import pt.paulinoo.dbotkt.command.CommandSpec
import pt.paulinoo.dbotkt.command.InvalidArgumentException
import pt.paulinoo.dbotkt.command.confirm
import pt.paulinoo.dbotkt.settings.GuildSettingsStore

class PrefixCommand(private val settings: GuildSettingsStore) : Command {
    override val spec =
        CommandSpec(
            name = "prefix",
            description = "Show, change or clear this server's command prefix",
            category = CommandCategory.SERVER,
            options = listOf(CommandOption.Text("prefix", "The new prefix, or 'clear' to use the default again", required = false)),
            access = Access.SERVER_ADMIN,
            details = "Use `clear` to go back to the global prefixes. *Requires Manage Server or bot admin.*",
        )

    override suspend fun execute(context: CommandContext) {
        val guildId = context.guild.idLong
        val requested = context.arguments.text("prefix")
        when {
            requested == null -> {
                val current = settings.get(guildId).prefix?.let { "`$it`" } ?: "global default"
                context.confirm("Current prefix: $current.\nUsage: `${spec.usage(context.prefix)}`")
            }
            requested.lowercase() in CLEAR_WORDS -> {
                settings.update(guildId) { it.copy(prefix = null) }
                context.confirm("Prefix reset to the global default.")
            }
            else -> {
                validate(requested)
                settings.update(guildId) { it.copy(prefix = requested) }
                context.confirm("Prefix set to `$requested`.")
            }
        }
    }

    private fun validate(prefix: String) {
        if (prefix.length > MAX_LENGTH || prefix.any { it.isWhitespace() || it == '`' }) {
            throw InvalidArgumentException("A prefix has at most $MAX_LENGTH characters, without spaces or backticks.")
        }
    }

    private companion object {
        const val MAX_LENGTH = 10
        val CLEAR_WORDS = setOf("clear", "reset", "none")
    }
}
