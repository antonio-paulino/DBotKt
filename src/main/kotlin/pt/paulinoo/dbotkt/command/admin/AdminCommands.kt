package pt.paulinoo.dbotkt.command.admin

import pt.paulinoo.dbotkt.access.Access
import pt.paulinoo.dbotkt.command.Command
import pt.paulinoo.dbotkt.command.CommandCategory
import pt.paulinoo.dbotkt.command.CommandContext
import pt.paulinoo.dbotkt.command.CommandSpec
import pt.paulinoo.dbotkt.command.Reply
import pt.paulinoo.dbotkt.monitoring.StatsService
import pt.paulinoo.dbotkt.ui.EmbedLevel
import pt.paulinoo.dbotkt.ui.Embeds
import pt.paulinoo.dbotkt.ui.View
import kotlin.time.Duration.Companion.seconds

class StatsCommand(private val stats: StatsService) : Command {
    override val spec =
        adminSpec("stats", "Show bot health and statistics (admin only)")
            .copy(
                details =
                    "Uptime, gateway ping, servers, members, voice connections, players, queue, " +
                        "totals (tracks played, commands, errors), YouTube audio sources, memory, CPU, threads, JVM and OS.",
            )

    override suspend fun execute(context: CommandContext) =
        context.reply(Reply(View(stats.panel(context.jda, context.user.name)), lifetime = 60.seconds, isPrivate = true))
}

class PingCommand : Command {
    override val spec = adminSpec("ping", "Show the gateway and REST latency (admin only)")

    override suspend fun execute(context: CommandContext) {
        val gatewayPing = context.jda.gatewayPing
        context.jda.restPing.queue { restPing ->
            val embed = Embeds.message(EmbedLevel.INFO, "**Gateway:** $gatewayPing ms\n**REST:** $restPing ms", "🏓 Pong!")
            context.reply(Reply(View(embed), lifetime = 20.seconds, isPrivate = true))
        }
    }
}

class ServersCommand : Command {
    override val spec = adminSpec("servers", "List the servers the bot is in (admin only)")

    override suspend fun execute(context: CommandContext) {
        val names = context.jda.guildCache.map { it.name }.sorted()
        val embed = Embeds.message(EmbedLevel.INFO, names.joinToString("\n"), "Connected Servers (${names.size})")
        context.reply(Reply(View(embed), lifetime = 20.seconds, isPrivate = true))
    }
}

private fun adminSpec(
    name: String,
    description: String,
) = CommandSpec(name, description, CommandCategory.ADMIN, access = Access.BOT_ADMIN, guildOnly = false)
