package pt.paulinoo.dbotkt.command.help

import net.dv8tion.jda.api.components.actionrow.ActionRow
import pt.paulinoo.dbotkt.audio.EqualizerPreset
import pt.paulinoo.dbotkt.command.Command
import pt.paulinoo.dbotkt.command.CommandCategory
import pt.paulinoo.dbotkt.command.CommandSpec
import pt.paulinoo.dbotkt.ui.ComponentIds
import pt.paulinoo.dbotkt.ui.EmbedLevel
import pt.paulinoo.dbotkt.ui.Embeds
import pt.paulinoo.dbotkt.ui.View
import pt.paulinoo.dbotkt.ui.pageButtons

/** Builds the help from the commands themselves, so it always matches what the bot can do. */
class HelpPages(commands: List<Command>) {
    private val specsByCategory: Map<CommandCategory, List<CommandSpec>> = commands.map { it.spec }.groupBy { it.category }

    /** Shows a zero-based [page], one per category. The admin category is only counted when [includeAdmin]. */
    fun render(
        page: Int,
        prefix: String,
        includeAdmin: Boolean,
    ): View {
        val categories = CommandCategory.entries.filter { includeAdmin || it != CommandCategory.ADMIN }
        val current = page.coerceIn(0, categories.lastIndex)
        val category = categories[current]

        val sections =
            listOfNotNull(introduction(category)) +
                specsByCategory[category].orEmpty().map { describe(it, prefix) } +
                listOfNotNull(footnote(category))
        val embed =
            Embeds.message(
                EmbedLevel.INFO,
                sections.joinToString("\n\n"),
                "${title(category)} — Help [${current + 1}/${categories.size}]",
            )
        return View(embed, listOf(ActionRow.of(pageButtons(ComponentIds.HELP_PAGE, current, categories.size))))
    }

    private fun describe(
        spec: CommandSpec,
        prefix: String,
    ): String {
        val aliases = if (spec.aliases.isEmpty()) "" else spec.aliases.joinToString(prefix = " (or ", postfix = ")") { "`$prefix$it`" }
        return listOfNotNull("`${spec.usage(prefix)}`$aliases", "${spec.description}.", spec.details).joinToString("\n")
    }

    private fun title(category: CommandCategory): String =
        when (category) {
            CommandCategory.PLAYBACK -> "🎵 Playback"
            CommandCategory.QUEUE -> "📋 Queue Management"
            CommandCategory.SOUND -> "🎧 Audio & Equalizer"
            CommandCategory.SERVER -> "⚙️ Server Settings & Prefixes"
            CommandCategory.ADMIN -> "🛡️ Admin & Monitoring"
        }

    private fun introduction(category: CommandCategory): String? =
        when (category) {
            CommandCategory.PLAYBACK ->
                "Every command also works as a slash command, for example `/play`."
            CommandCategory.SERVER ->
                """
                **How prefixes work:**
                The bot listens for commands that start with a prefix. By default it uses the global prefixes set through the `PREFIXES` environment variable (e.g. `!` and `.`).
                Each server can set its own prefix. When it does, only that prefix works there and the global ones are ignored. Slash commands always work.
                """.trimIndent()
            CommandCategory.ADMIN ->
                "These commands are restricted to **bot admins** (users listed in `ADMIN_IDS`)."
            CommandCategory.QUEUE, CommandCategory.SOUND -> null
        }

    private fun footnote(category: CommandCategory): String? =
        when (category) {
            CommandCategory.PLAYBACK ->
                "**Voice access:** To start playback, join a voice channel. Controls that change playback require you to be " +
                    "in the same channel as the bot. Members with **Manage Server** may control an existing player from another channel."
            CommandCategory.QUEUE ->
                "Everyone can view the queue. Commands that change it follow the voice access rules on the Playback page."
            CommandCategory.SOUND ->
                "**Available presets:**\n" +
                    EqualizerPreset.entries.joinToString("\n") { "• `${it.id}` — ${it.description}" }
            CommandCategory.ADMIN ->
                "**Health endpoint:**\nWhen enabled, the bot serves `GET /health` on the configured port (default `8080`). It returns " +
                    "200 when healthy and 503 when the Discord gateway is down. Docker's `HEALTHCHECK` uses it."
            CommandCategory.SERVER -> null
        }
}
