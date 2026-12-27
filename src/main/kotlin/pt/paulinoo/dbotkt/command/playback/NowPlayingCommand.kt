package pt.paulinoo.dbotkt.command.playback

import pt.paulinoo.dbotkt.audio.ActionResult
import pt.paulinoo.dbotkt.audio.MusicService
import pt.paulinoo.dbotkt.command.Command
import pt.paulinoo.dbotkt.command.CommandCategory
import pt.paulinoo.dbotkt.command.CommandContext
import pt.paulinoo.dbotkt.command.CommandSpec
import pt.paulinoo.dbotkt.command.confirm
import pt.paulinoo.dbotkt.command.reject
import pt.paulinoo.dbotkt.ui.PlayerPanelManager
import pt.paulinoo.dbotkt.ui.clock
import pt.paulinoo.dbotkt.ui.link
import pt.paulinoo.dbotkt.ui.problem
import pt.paulinoo.dbotkt.ui.toClock
import kotlin.time.Duration.Companion.milliseconds

class NowPlayingCommand(
    private val music: MusicService,
    private val panels: PlayerPanelManager,
) : Command {
    override val spec =
        CommandSpec(
            name = "nowplaying",
            description = "Show the current track and bring the player controls back into view",
            category = CommandCategory.PLAYBACK,
            aliases = listOf("np"),
        )

    override suspend fun execute(context: CommandContext) {
        val player = music.player(context.guild.idLong)
        val track = player?.currentTrack ?: return context.reject(checkNotNull(ActionResult.NOTHING_PLAYING.problem()))
        context.confirm("${track.link}\n${track.position.milliseconds.toClock()} / ${track.clock}")
        panels.moveTo(player, context.channel)
    }
}
