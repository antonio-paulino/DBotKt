package pt.paulinoo.dbotkt.command.queue

import pt.paulinoo.dbotkt.audio.ActionResult
import pt.paulinoo.dbotkt.audio.MusicService
import pt.paulinoo.dbotkt.command.Command
import pt.paulinoo.dbotkt.command.CommandCategory
import pt.paulinoo.dbotkt.command.CommandContext
import pt.paulinoo.dbotkt.command.CommandOption
import pt.paulinoo.dbotkt.command.CommandSpec
import pt.paulinoo.dbotkt.command.Reply
import pt.paulinoo.dbotkt.command.reject
import pt.paulinoo.dbotkt.ui.QueueView
import pt.paulinoo.dbotkt.ui.problem

class QueueCommand(private val music: MusicService) : Command {
    override val spec =
        CommandSpec(
            name = "queue",
            description = "Show the queue, 10 tracks per page",
            category = CommandCategory.QUEUE,
            options = listOf(CommandOption.Number("page", "Page to open", 1..Int.MAX_VALUE, required = false)),
        )

    override suspend fun execute(context: CommandContext) {
        val player =
            music.player(context.guild.idLong)
                ?: return context.reject(checkNotNull(ActionResult.NO_PLAYER.problem()))
        val page = context.arguments.number("page") ?: 1
        context.reply(Reply(QueueView.render(player, page - 1), isPrivate = true))
    }
}
