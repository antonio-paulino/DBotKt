package pt.paulinoo.dbotkt.command

import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent
import net.dv8tion.jda.api.interactions.InteractionContextType
import net.dv8tion.jda.api.interactions.commands.OptionType
import net.dv8tion.jda.api.interactions.commands.build.Commands
import net.dv8tion.jda.api.interactions.commands.build.OptionData
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData

/** Translates between [CommandSpec]s and Discord's slash commands. */
object SlashCommands {
    fun describe(spec: CommandSpec): SlashCommandData {
        val command = Commands.slash(spec.name, spec.description).addOptions(spec.options.map(::describe))
        return if (spec.guildOnly) {
            command.setContexts(InteractionContextType.GUILD)
        } else {
            command.setContexts(InteractionContextType.GUILD, InteractionContextType.BOT_DM)
        }
    }

    /** Discord already checked these values against the registered options. */
    fun arguments(
        spec: CommandSpec,
        event: SlashCommandInteractionEvent,
    ): Arguments {
        val values =
            spec.options.mapNotNull { option ->
                event.getOption(option.name)?.let { value ->
                    option.name to
                        when (option) {
                            is CommandOption.Text -> value.asString
                            is CommandOption.Number -> value.asInt
                        }
                }
            }
        return Arguments(values.toMap())
    }

    private fun describe(option: CommandOption): OptionData =
        when (option) {
            is CommandOption.Text ->
                OptionData(OptionType.STRING, option.name, option.description, option.required).apply {
                    option.choices.forEach { addChoice(it.label, it.id) }
                }
            is CommandOption.Number ->
                OptionData(OptionType.INTEGER, option.name, option.description, option.required)
                    .setRequiredRange(option.range.first.toLong(), option.range.last.toLong())
        }
}
