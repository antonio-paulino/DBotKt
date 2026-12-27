package pt.paulinoo.dbotkt.command

import pt.paulinoo.dbotkt.access.Access

/** A bot command. It is written once and works both with a prefix and as a slash command. */
interface Command {
    val spec: CommandSpec

    suspend fun execute(context: CommandContext)
}

/** Everything the bot needs to know to register, parse, authorise and document a command. */
data class CommandSpec(
    val name: String,
    /** Shown in Discord's command picker, which allows at most 100 characters. */
    val description: String,
    val category: CommandCategory,
    val options: List<CommandOption> = emptyList(),
    val aliases: List<String> = emptyList(),
    val access: Access = Access.EVERYONE,
    val guildOnly: Boolean = true,
    /** Extra explanation for the help pages. */
    val details: String? = null,
) {
    fun usage(prefix: String): String =
        (listOf(prefix + name) + options.map { if (it.required) "<${it.name}>" else "[${it.name}]" }).joinToString(" ")
}

enum class CommandCategory { PLAYBACK, QUEUE, SOUND, SERVER, ADMIN }

sealed interface CommandOption {
    val name: String
    val description: String
    val required: Boolean

    /** Free text, or one of [choices] when there are any. In prefix commands it takes all remaining words. */
    data class Text(
        override val name: String,
        override val description: String,
        override val required: Boolean = true,
        val choices: List<Choice> = emptyList(),
    ) : CommandOption

    data class Number(
        override val name: String,
        override val description: String,
        val range: IntRange,
        override val required: Boolean = true,
    ) : CommandOption
}

data class Choice(val id: String, val label: String)
