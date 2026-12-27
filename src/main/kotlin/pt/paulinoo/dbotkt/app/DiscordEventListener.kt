package pt.paulinoo.dbotkt.app

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import net.dv8tion.jda.api.events.guild.voice.GuildVoiceUpdateEvent
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent
import net.dv8tion.jda.api.events.interaction.component.ButtonInteractionEvent
import net.dv8tion.jda.api.events.interaction.component.StringSelectInteractionEvent
import net.dv8tion.jda.api.events.message.MessageReceivedEvent
import net.dv8tion.jda.api.hooks.ListenerAdapter
import pt.paulinoo.dbotkt.command.CommandDispatcher
import pt.paulinoo.dbotkt.interaction.ComponentDispatcher

/** The only place that receives Discord events. Work runs in [scope], so JDA's threads stay free. */
class DiscordEventListener(
    private val scope: CoroutineScope,
    private val commands: CommandDispatcher,
    private val components: ComponentDispatcher,
    private val voice: VoiceChannelMonitor,
) : ListenerAdapter() {
    override fun onMessageReceived(event: MessageReceivedEvent) {
        scope.launch { commands.handle(event) }
    }

    override fun onSlashCommandInteraction(event: SlashCommandInteractionEvent) {
        scope.launch { commands.handle(event) }
    }

    override fun onButtonInteraction(event: ButtonInteractionEvent) {
        scope.launch { components.handle(event) }
    }

    override fun onStringSelectInteraction(event: StringSelectInteractionEvent) {
        scope.launch { components.handle(event) }
    }

    override fun onGuildVoiceUpdate(event: GuildVoiceUpdateEvent) = voice.handle(event)
}
