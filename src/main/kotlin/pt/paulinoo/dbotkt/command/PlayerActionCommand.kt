package pt.paulinoo.dbotkt.command

import pt.paulinoo.dbotkt.audio.ActionResult
import pt.paulinoo.dbotkt.ui.problem

/** A command that performs one player action and reports how it went. */
class PlayerActionCommand(
    override val spec: CommandSpec,
    private val action: (CommandContext) -> ActionResult,
    private val confirmation: (CommandContext) -> String,
) : Command {
    override suspend fun execute(context: CommandContext) {
        val problem = action(context).problem()
        if (problem == null) context.confirm(confirmation(context)) else context.reject(problem)
    }
}
