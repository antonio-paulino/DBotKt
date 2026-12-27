package pt.paulinoo.dbotkt.command.playback

import pt.paulinoo.dbotkt.access.Access
import pt.paulinoo.dbotkt.audio.LoopMode
import pt.paulinoo.dbotkt.audio.MusicService
import pt.paulinoo.dbotkt.command.Choice
import pt.paulinoo.dbotkt.command.Command
import pt.paulinoo.dbotkt.command.CommandCategory
import pt.paulinoo.dbotkt.command.CommandOption
import pt.paulinoo.dbotkt.command.CommandSpec
import pt.paulinoo.dbotkt.command.InvalidArgumentException
import pt.paulinoo.dbotkt.command.PlayerActionCommand
import pt.paulinoo.dbotkt.ui.PlayerPanelManager
import pt.paulinoo.dbotkt.ui.parseClock
import pt.paulinoo.dbotkt.ui.toClock

fun playbackCommands(
    music: MusicService,
    panels: PlayerPanelManager,
): List<Command> =
    listOf(
        PlayCommand(music),
        PlayerActionCommand(
            spec = spec("pause", "Pause playback"),
            action = { music.pause(it.guild.idLong) },
            confirmation = { "Playback paused." },
        ),
        PlayerActionCommand(
            spec = spec("resume", "Resume playback"),
            action = { music.resume(it.guild.idLong) },
            confirmation = { "Playback resumed." },
        ),
        PlayerActionCommand(
            spec = spec("skip", "Skip the current track"),
            action = { music.skip(it.guild.idLong) },
            confirmation = { "Track skipped." },
        ),
        PlayerActionCommand(
            spec = spec("skipto", "Skip directly to a position in the queue", QUEUE_POSITION),
            action = { music.skipTo(it.guild.idLong, it.arguments.requireNumber(QUEUE_POSITION.name)) },
            confirmation = { "Skipped to track number ${it.arguments.requireNumber(QUEUE_POSITION.name)}." },
        ),
        PlayerActionCommand(
            spec = spec("seek", "Jump to a time in the current track", SEEK_TIME),
            action = { music.seek(it.guild.idLong, parseSeekTime(it.arguments.requireText(SEEK_TIME.name))) },
            confirmation = { "Moved to ${parseSeekTime(it.arguments.requireText(SEEK_TIME.name)).toClock()}." },
        ),
        PlayerActionCommand(
            spec =
                spec("loop", "Repeat the current track or the whole queue", LOOP_MODE)
                    .copy(details = "Without a mode it switches between track, queue and off."),
            action = { context ->
                val mode = context.arguments.text(LOOP_MODE.name)?.let { id -> LoopMode.entries.first { it.id == id } }
                music.setLoop(context.guild.idLong, mode)
            },
            confirmation = { "Loop mode: **${music.player(it.guild.idLong)?.loopMode?.displayName}**." },
        ),
        PlayerActionCommand(
            spec = spec("stop", "Stop playback, clear the queue and leave the voice channel"),
            action = { music.stop(it.guild) },
            confirmation = { "Playback stopped." },
        ),
        NowPlayingCommand(music, panels),
    )

private val QUEUE_POSITION = CommandOption.Number("position", "Position in the queue", 1..Int.MAX_VALUE)
private val SEEK_TIME = CommandOption.Text("time", "Where to jump to, such as 1:30 or 90")
private val LOOP_MODE =
    CommandOption.Text("mode", "What to repeat", required = false, choices = LoopMode.entries.map { Choice(it.id, it.displayName) })

private fun spec(
    name: String,
    description: String,
    vararg options: CommandOption,
) = CommandSpec(name, description, CommandCategory.PLAYBACK, options.toList(), access = Access.VOICE_CONTROL)

private fun parseSeekTime(text: String) =
    parseClock(text) ?: throw InvalidArgumentException("`$text` is not a time. Use something like `1:30` or `90`.")
