package pt.paulinoo.dbotkt.command.server

import pt.paulinoo.dbotkt.access.Access
import pt.paulinoo.dbotkt.command.Command
import pt.paulinoo.dbotkt.command.CommandCategory
import pt.paulinoo.dbotkt.command.CommandContext
import pt.paulinoo.dbotkt.command.CommandSpec
import pt.paulinoo.dbotkt.command.Reply
import pt.paulinoo.dbotkt.settings.GuildSettingsStore
import pt.paulinoo.dbotkt.ui.EmbedLevel
import pt.paulinoo.dbotkt.ui.Embeds
import pt.paulinoo.dbotkt.ui.View
import kotlin.time.Duration.Companion.seconds

class SettingsCommand(private val settings: GuildSettingsStore) : Command {
    override val spec =
        CommandSpec(
            name = "settings",
            description = "Show this server's settings",
            category = CommandCategory.SERVER,
            access = Access.SERVER_ADMIN,
            details = "Shows the prefix, volume and equalizer. *Requires Manage Server or bot admin.*",
        )

    override suspend fun execute(context: CommandContext) {
        val current = settings.get(context.guild.idLong)
        val embed =
            Embeds.builder(EmbedLevel.INFO, "⚙️ Server Settings")
                .addField("Prefix", current.prefix?.let { "`$it`" } ?: "global default", true)
                .addField("Volume", current.volume?.let { "$it%" } ?: "default", true)
                .addField("Equalizer", current.equalizer.displayName, true)
                .build()
        context.reply(Reply(View(embed), lifetime = 30.seconds, isPrivate = true))
    }
}
