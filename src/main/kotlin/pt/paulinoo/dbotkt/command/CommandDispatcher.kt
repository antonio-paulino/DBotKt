package pt.paulinoo.dbotkt.command

import kotlinx.coroutines.CancellationException
import net.dv8tion.jda.api.entities.Guild
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent
import net.dv8tion.jda.api.events.message.MessageReceivedEvent
import net.dv8tion.jda.api.exceptions.InsufficientPermissionException
import org.slf4j.LoggerFactory
import pt.paulinoo.dbotkt.access.Access
import pt.paulinoo.dbotkt.access.AccessPolicy
import pt.paulinoo.dbotkt.monitoring.BotMetrics
import pt.paulinoo.dbotkt.settings.PrefixResolver
import pt.paulinoo.dbotkt.ui.EmbedLevel
import kotlin.time.DurationUnit

/** Recognises commands in messages and interactions, checks them and runs them. */
class CommandDispatcher(
    private val registry: CommandRegistry,
    private val access: AccessPolicy,
    private val cooldowns: CooldownManager,
    private val prefixes: PrefixResolver,
    private val metrics: BotMetrics,
) {
    private val logger = LoggerFactory.getLogger(CommandDispatcher::class.java)

    suspend fun handle(event: MessageReceivedEvent) {
        if (!event.isFromGuild || event.author.isBot || event.isWebhookMessage) return

        val guildId = event.guild.idLong
        val content = prefixes.stripPrefix(guildId, event.message.contentRaw) ?: return
        val words = content.split(whitespace).filter { it.isNotEmpty() }
        val command = registry.find(words.firstOrNull() ?: return) ?: return
        // Admin commands stay invisible to everyone else instead of announcing themselves in the channel.
        if (command.spec.access == Access.BOT_ADMIN && !access.isBotAdmin(event.author)) return

        val prefix = prefixes.primary(guildId)
        run(command, MessageCommandContext(event, prefix)) {
            MessageCommandContext(event, prefix, ArgumentParser.parse(command.spec.options, words.drop(1)))
        }
    }

    suspend fun handle(event: SlashCommandInteractionEvent) {
        val command = registry.find(event.name) ?: return
        val context = SlashCommandContext(event, prefixes.primary(event.guild?.idLong), SlashCommands.arguments(command.spec, event))
        run(command, context) { context }
    }

    private suspend fun run(
        command: Command,
        caller: CommandContext,
        withArguments: () -> CommandContext,
    ) {
        val spec = command.spec
        try {
            access.denialReason(spec.access, caller.user, caller.guildOrNull, caller.member)?.let { return caller.reject(it) }

            val remaining = cooldowns.tryAcquire(caller.user.idLong, spec.name)
            if (remaining.isPositive()) {
                val seconds = remaining.toDouble(DurationUnit.SECONDS)
                return caller.reject("Slow down — try again in ${kotlin.math.ceil(seconds).toInt()}s.")
            }

            val context = withArguments()
            metrics.commandExecuted()
            logger.info("{} ran '{}' in {}", caller.user.name, spec.name, caller.guildOrNull.describe())
            command.execute(context)
        } catch (e: InvalidArgumentException) {
            caller.reject("${e.message}\nUsage: `${spec.usage(caller.prefix)}`")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            metrics.errorOccurred()
            logger.error("Command '{}' failed in {}", spec.name, caller.guildOrNull.describe(), e)
            reportFailure(caller, e)
        }
    }

    private fun reportFailure(
        caller: CommandContext,
        cause: Exception,
    ) {
        val message =
            if (cause is InsufficientPermissionException) {
                "I need the **${cause.permission.getName()}** permission to do that."
            } else {
                "The command could not be completed. Please try again."
            }
        try {
            caller.reject(message, EmbedLevel.ERROR)
        } catch (e: InsufficientPermissionException) {
            logger.warn("Cannot answer in {}: missing {}", caller.guildOrNull.describe(), e.permission)
        }
    }

    private fun Guild?.describe(): String = this?.let { "${it.name} (${it.id})" } ?: "a direct message"

    private companion object {
        val whitespace = Regex("\\s+")
    }
}
