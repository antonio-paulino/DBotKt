package pt.paulinoo.dbotkt.app

import club.minnced.discord.jdave.interop.JDaveSessionFactory
import com.sedmelluq.discord.lavaplayer.jdaudp.NativeAudioSendFactory
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import net.dv8tion.jda.api.JDA
import net.dv8tion.jda.api.JDABuilder
import net.dv8tion.jda.api.audio.AudioModuleConfig
import net.dv8tion.jda.api.entities.Activity
import net.dv8tion.jda.api.requests.GatewayIntent
import net.dv8tion.jda.api.utils.MemberCachePolicy
import net.dv8tion.jda.api.utils.cache.CacheFlag
import org.slf4j.LoggerFactory
import pt.paulinoo.dbotkt.access.AccessPolicy
import pt.paulinoo.dbotkt.audio.AudioPlayerManagers
import pt.paulinoo.dbotkt.audio.MusicService
import pt.paulinoo.dbotkt.audio.TrackPreparer
import pt.paulinoo.dbotkt.command.Command
import pt.paulinoo.dbotkt.command.CommandDispatcher
import pt.paulinoo.dbotkt.command.CommandRegistry
import pt.paulinoo.dbotkt.command.CooldownManager
import pt.paulinoo.dbotkt.command.SlashCommands
import pt.paulinoo.dbotkt.command.admin.PingCommand
import pt.paulinoo.dbotkt.command.admin.ServersCommand
import pt.paulinoo.dbotkt.command.admin.StatsCommand
import pt.paulinoo.dbotkt.command.help.HelpCommand
import pt.paulinoo.dbotkt.command.help.HelpPages
import pt.paulinoo.dbotkt.command.playback.playbackCommands
import pt.paulinoo.dbotkt.command.queue.queueCommands
import pt.paulinoo.dbotkt.command.server.PrefixCommand
import pt.paulinoo.dbotkt.command.server.SettingsCommand
import pt.paulinoo.dbotkt.command.sound.soundCommands
import pt.paulinoo.dbotkt.config.BotConfig
import pt.paulinoo.dbotkt.interaction.ComponentDispatcher
import pt.paulinoo.dbotkt.interaction.informationControls
import pt.paulinoo.dbotkt.interaction.playerControls
import pt.paulinoo.dbotkt.lyrics.LrcLibClient
import pt.paulinoo.dbotkt.monitoring.BotMetrics
import pt.paulinoo.dbotkt.monitoring.HealthServer
import pt.paulinoo.dbotkt.monitoring.HealthStatus
import pt.paulinoo.dbotkt.monitoring.StatsService
import pt.paulinoo.dbotkt.settings.GuildSettingsStore
import pt.paulinoo.dbotkt.settings.PrefixResolver
import pt.paulinoo.dbotkt.ui.PlaybackNotices
import pt.paulinoo.dbotkt.ui.PlayerPanelManager
import java.time.Duration

/** Creates every part of the bot, connects them, and owns their lifecycle. */
class BotApplication(private val config: BotConfig) : AutoCloseable {
    private val logger = LoggerFactory.getLogger(BotApplication::class.java)
    private val metrics = BotMetrics()
    private val scope =
        CoroutineScope(
            Dispatchers.Default + SupervisorJob() +
                CoroutineExceptionHandler { _, error ->
                    metrics.errorOccurred()
                    logger.error("Unhandled error", error)
                },
        )

    private val settings = GuildSettingsStore(config.guildSettingsFile)
    private val prefixes = PrefixResolver(settings, config.prefixes)
    private val access = AccessPolicy(config.adminIds)
    private val lyrics = LrcLibClient()
    private val panels = PlayerPanelManager()
    private val preparer = TrackPreparer()
    private val music =
        MusicService(
            playerManager = AudioPlayerManagers.create(config.spotify, config.youtube, metrics, preparer),
            settings = settings,
            metrics = metrics,
            listeners = listOf(panels, PlaybackNotices()),
            scope = scope,
            prepare = preparer::prepare,
        )

    private val commands: List<Command> =
        playbackCommands(music, panels) +
            queueCommands(music) +
            soundCommands(music, lyrics) +
            listOf(
                PrefixCommand(settings),
                SettingsCommand(settings),
                HelpCommand(access) { helpPages },
                StatsCommand(StatsService(music, metrics)),
                PingCommand(),
                ServersCommand(),
            )
    private val helpPages: HelpPages = HelpPages(commands)

    private val eventListener =
        DiscordEventListener(
            scope = scope,
            commands =
                CommandDispatcher(
                    registry = CommandRegistry(commands),
                    access = access,
                    cooldowns = CooldownManager(config.commandCooldown),
                    prefixes = prefixes,
                    metrics = metrics,
                ),
            components =
                ComponentDispatcher(
                    handlers = playerControls(music) + informationControls(music, lyrics, helpPages, access, prefixes),
                    access = access,
                    metrics = metrics,
                ),
            voice = VoiceChannelMonitor(music, scope),
        )

    @Volatile
    private var jda: JDA? = null

    @Volatile
    private var health: HealthServer? = null

    /** Connects to Discord and returns once the bot is ready. */
    fun start() {
        val connected = connect().also { jda = it }
        connected.awaitReady()
        connected.updateCommands().addCommands(commands.map { SlashCommands.describe(it.spec) }).queue()
        health =
            config.healthPort?.let { port ->
                HealthServer(port) {
                    HealthStatus(connected.status == JDA.Status.CONNECTED, connected.status.name)
                }.apply { start() }
            }
        logger.info("Ready in {} server(s)", connected.guildCache.size())
    }

    /** Leaves every voice channel and disconnects. Each step runs even when an earlier one fails. */
    override fun close() {
        logger.info("Shutting down")
        attempt("health endpoint") { health?.close() }
        attempt("music service") { music.close() }
        attempt("lyrics client") { lyrics.close() }
        attempt("Discord connection") { jda?.let(::disconnect) }
        scope.cancel()
    }

    /** Subscribes only to what the bot uses, which keeps traffic and memory low across many servers. */
    private fun connect(): JDA =
        JDABuilder.createLight(
            config.discordToken,
            GatewayIntent.GUILD_MESSAGES,
            GatewayIntent.MESSAGE_CONTENT,
            GatewayIntent.GUILD_VOICE_STATES,
        )
            .enableCache(CacheFlag.VOICE_STATE)
            .setMemberCachePolicy(MemberCachePolicy.VOICE)
            .setAudioModuleConfig(
                AudioModuleConfig()
                    .withAudioSendFactory(NativeAudioSendFactory())
                    .withDaveSessionFactory(JDaveSessionFactory()),
            )
            // JDA's own hook would run alongside ours and could shut it down before the players are closed.
            .setEnableShutdownHook(false)
            .setActivity(Activity.listening("/help"))
            .addEventListeners(eventListener)
            .build()

    private fun disconnect(jda: JDA) {
        jda.shutdown()
        if (!jda.awaitShutdown(Duration.ofSeconds(10))) {
            jda.shutdownNow()
            jda.awaitShutdown(Duration.ofSeconds(5))
        }
    }

    private fun attempt(
        part: String,
        action: () -> Unit,
    ) {
        try {
            action()
        } catch (e: Exception) {
            logger.error("Could not close the {} cleanly", part, e)
        }
    }
}
