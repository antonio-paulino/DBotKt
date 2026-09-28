package pt.paulinoo.dbotkt.bot

import club.minnced.discord.jdave.interop.JDaveSessionFactory
import com.sedmelluq.discord.lavaplayer.jdaudp.NativeAudioSendFactory
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import net.dv8tion.jda.api.JDABuilder
import net.dv8tion.jda.api.audio.AudioModuleConfig
import net.dv8tion.jda.api.entities.Activity
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent
import net.dv8tion.jda.api.events.interaction.component.ButtonInteractionEvent
import net.dv8tion.jda.api.events.message.MessageReceivedEvent
import net.dv8tion.jda.api.hooks.ListenerAdapter
import net.dv8tion.jda.api.requests.GatewayIntent
import org.slf4j.LoggerFactory
import pt.paulinoo.dbotkt.commands.help.HelpPaginationListener
import pt.paulinoo.dbotkt.di.ServiceLocator
import pt.paulinoo.dbotkt.di.ServiceLocator.audioManager
import pt.paulinoo.dbotkt.health.HealthServer
import pt.paulinoo.dbotkt.metrics.BotMetrics
import pt.paulinoo.dbotkt.player.listeners.ButtonListener
import pt.paulinoo.dbotkt.player.listeners.EqualizerSelectListener
import pt.paulinoo.dbotkt.player.listeners.LyricsSelectListener
import pt.paulinoo.dbotkt.player.listeners.QueueButtonListener
import pt.paulinoo.dbotkt.player.listeners.VoiceChannelEmptyListener
import java.time.Duration

class DiscordBot() : CoroutineScope {
    private val logger = LoggerFactory.getLogger(DiscordBot::class.java)
    private var token: String =
        System.getenv("DISCORD_TOKEN")
            ?: throw IllegalArgumentException("DISCORD_TOKEN environment variable is not set")

    private val job = SupervisorJob()
    private val exceptionHandler =
        CoroutineExceptionHandler { _, error ->
            BotMetrics.errorOccurred()
            logger.error("Unhandled bot event", error)
        }
    override val coroutineContext = Dispatchers.Default + job + exceptionHandler

    @OptIn(DelicateCoroutinesApi::class)
    private val jda =
        JDABuilder.createDefault(token)
            .enableIntents(
                GatewayIntent.GUILD_MESSAGES,
                GatewayIntent.MESSAGE_CONTENT,
                GatewayIntent.GUILD_VOICE_STATES,
            )
            .addEventListeners(
                object : ListenerAdapter() {
                    override fun onMessageReceived(event: MessageReceivedEvent) {
                        launch {
                            ServiceLocator.commandHandler.handle(event)
                        }
                    }

                    override fun onButtonInteraction(event: ButtonInteractionEvent) {
                        launch {
                            ServiceLocator.buttonHandler.handle(event)
                        }
                    }

                    override fun onSlashCommandInteraction(event: SlashCommandInteractionEvent) {
                        launch {
                            ServiceLocator.slashCommandHandler.handle(event)
                        }
                    }
                },
                QueueButtonListener(audioManager),
                ButtonListener(audioManager),
                HelpPaginationListener(),
                EqualizerSelectListener(audioManager),
                LyricsSelectListener(audioManager, this),
                VoiceChannelEmptyListener(audioManager),
            )
            .setAudioModuleConfig(
                AudioModuleConfig()
                    .withAudioSendFactory(
                        NativeAudioSendFactory(),
                    )
                    .withDaveSessionFactory(JDaveSessionFactory()),
            )
            .setActivity(Activity.listening("/help"))
            .build()
            .awaitReady()

    private val healthServer: HealthServer? = startHealthServer()

    init {
        registerCommands()
    }

    private fun registerCommands() {
        val commands = ServiceLocator.slashCommandHandler.commands
        jda.updateCommands().addCommands(commands.map { it.getCommandData() }).queue()
    }

    private fun startHealthServer(): HealthServer? {
        val enabled = System.getenv("HEALTH_ENABLED")?.toBooleanStrictOrNull() ?: true
        if (!enabled) return null
        val portValue = System.getenv("HEALTH_PORT") ?: "8080"
        if (portValue.equals("off", ignoreCase = true) || portValue.isBlank()) return null
        val port =
            portValue.toIntOrNull()
                ?.takeIf { it in 1..65_535 }
                ?: throw IllegalArgumentException("HEALTH_PORT must be a number between 1 and 65535, or 'off'")

        return HealthServer(port) {
            val healthy = jda.status == net.dv8tion.jda.api.JDA.Status.CONNECTED
            healthy to "{\"healthy\":$healthy,\"status\":\"${jda.status.name}\"}"
        }.also { it.start() }
    }

    fun shutdown() {
        healthServer?.stop()
        try {
            audioManager.shutdown()
        } catch (e: Exception) {
            BotMetrics.errorOccurred()
            logger.error("Failed to close audio resources cleanly", e)
        } finally {
            try {
                jda.shutdown()
                if (!jda.awaitShutdown(Duration.ofSeconds(10))) {
                    jda.shutdownNow()
                    jda.awaitShutdown()
                }
            } finally {
                job.cancel()
            }
        }
    }
}
