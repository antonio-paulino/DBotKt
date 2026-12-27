package pt.paulinoo.dbotkt.command

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import net.dv8tion.jda.api.components.buttons.Button
import net.dv8tion.jda.api.entities.MessageEmbed
import pt.paulinoo.dbotkt.access.AccessPolicy
import pt.paulinoo.dbotkt.audio.MusicService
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
import pt.paulinoo.dbotkt.lyrics.LrcLibClient
import pt.paulinoo.dbotkt.monitoring.BotMetrics
import pt.paulinoo.dbotkt.monitoring.StatsService
import pt.paulinoo.dbotkt.settings.GuildSettingsStore
import pt.paulinoo.dbotkt.testing.FakePlayerManager
import pt.paulinoo.dbotkt.ui.PlayerPanelManager
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Checks the real commands against Discord's limits and the help pages. */
class CommandCatalogTest {
    private val settings = GuildSettingsStore(Path.of("does-not-exist", "settings.json"))
    private val metrics = BotMetrics()
    private val music = MusicService(FakePlayerManager(), settings, metrics, emptyList(), CoroutineScope(Dispatchers.Default))
    private val commands: List<Command> =
        playbackCommands(music, PlayerPanelManager()) + queueCommands(music) + soundCommands(music, LrcLibClient()) +
            listOf(
                PrefixCommand(settings),
                SettingsCommand(settings),
                HelpCommand(AccessPolicy(emptySet())) { error("not used") },
                StatsCommand(StatsService(music, metrics)),
                PingCommand(),
                ServersCommand(),
            )
    private val help = HelpPages(commands)

    @Test
    fun everyCommandIsAValidSlashCommand() {
        // JDA validates names, lengths and option rules while building.
        val described = commands.map { SlashCommands.describe(it.spec) }
        assertEquals(commands.size, described.map { it.name }.toSet().size)
    }

    @Test
    fun existingCommandsKeepTheirNames() {
        val registry = CommandRegistry(commands)
        val names =
            "play pause resume skip skipto stop queue clearqueue shuffle reverse swap remove volume eq lyrics " +
                "settings prefix stats servers help ping"
        names.split(" ").forEach { assertNotNull(registry.find(it.uppercase()), it) }
    }

    @Test
    fun helpDocumentsEveryCommandWithinDiscordsLimit() {
        val pages = (0..4).map { help.render(it, "?", includeAdmin = true).embed.description!! }
        pages.forEach { assertTrue(it.length < MessageEmbed.DESCRIPTION_MAX_LENGTH && !it.endsWith("…")) }
        commands.forEach { assertContains(pages.joinToString(), "`${it.spec.usage("?")}`") }
    }

    @Test
    fun adminHelpIsNotReachableForOthers() {
        val last = help.render(99, "!", includeAdmin = false)
        assertContains(last.embed.title!!, "[4/4]")
        assertFalse(last.embed.description!!.contains("ADMIN_IDS"))
        assertTrue(last.rows.single().components.none { (it as Button).customId == "help_page:4" })
    }
}
