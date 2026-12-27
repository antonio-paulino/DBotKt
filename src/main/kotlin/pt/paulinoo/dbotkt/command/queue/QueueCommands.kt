package pt.paulinoo.dbotkt.command.queue

import pt.paulinoo.dbotkt.access.Access
import pt.paulinoo.dbotkt.audio.MusicService
import pt.paulinoo.dbotkt.command.Command
import pt.paulinoo.dbotkt.command.CommandCategory
import pt.paulinoo.dbotkt.command.CommandOption
import pt.paulinoo.dbotkt.command.CommandSpec
import pt.paulinoo.dbotkt.command.PlayerActionCommand

fun queueCommands(music: MusicService): List<Command> =
    listOf(
        QueueCommand(music),
        PlayerActionCommand(
            spec = spec("clearqueue", "Remove every track from the queue, keeping the current one playing"),
            action = { music.clearQueue(it.guild.idLong) },
            confirmation = { "Queue cleared." },
        ),
        PlayerActionCommand(
            spec = spec("shuffle", "Shuffle the queue"),
            action = { music.shuffle(it.guild.idLong) },
            confirmation = { "Queue shuffled." },
        ),
        PlayerActionCommand(
            spec = spec("reverse", "Reverse the queue"),
            action = { music.reverse(it.guild.idLong) },
            confirmation = { "Queue reversed." },
        ),
        PlayerActionCommand(
            spec = spec("swap", "Swap two tracks in the queue", FIRST, SECOND),
            action = {
                music.swap(it.guild.idLong, it.arguments.requireNumber(FIRST.name), it.arguments.requireNumber(SECOND.name))
            },
            confirmation = {
                "Swapped track ${it.arguments.requireNumber(FIRST.name)} with track ${it.arguments.requireNumber(SECOND.name)}."
            },
        ),
        PlayerActionCommand(
            spec = spec("remove", "Remove a track from the queue", POSITION),
            action = { music.remove(it.guild.idLong, it.arguments.requireNumber(POSITION.name)) },
            confirmation = { "Removed track ${it.arguments.requireNumber(POSITION.name)} from the queue." },
        ),
    )

private val POSITION = position("position", "Position in the queue")
private val FIRST = position("first", "Position of the first track")
private val SECOND = position("second", "Position of the second track")

private fun position(
    name: String,
    description: String,
) = CommandOption.Number(name, description, 1..Int.MAX_VALUE)

private fun spec(
    name: String,
    description: String,
    vararg options: CommandOption,
) = CommandSpec(name, description, CommandCategory.QUEUE, options.toList(), access = Access.VOICE_CONTROL)
