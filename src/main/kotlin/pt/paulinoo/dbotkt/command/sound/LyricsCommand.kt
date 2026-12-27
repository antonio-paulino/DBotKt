package pt.paulinoo.dbotkt.command.sound

import pt.paulinoo.dbotkt.audio.ActionResult
import pt.paulinoo.dbotkt.audio.MusicService
import pt.paulinoo.dbotkt.command.Command
import pt.paulinoo.dbotkt.command.CommandCategory
import pt.paulinoo.dbotkt.command.CommandContext
import pt.paulinoo.dbotkt.command.CommandSpec
import pt.paulinoo.dbotkt.command.Reply
import pt.paulinoo.dbotkt.command.reject
import pt.paulinoo.dbotkt.lyrics.LrcLibClient
import pt.paulinoo.dbotkt.lyrics.LyricsView
import pt.paulinoo.dbotkt.ui.problem

class LyricsCommand(
    private val music: MusicService,
    private val lyrics: LrcLibClient,
) : Command {
    override val spec =
        CommandSpec(
            name = "lyrics",
            description = "Show the lyrics of the current track",
            category = CommandCategory.SOUND,
            details = "Shows the best match, with a menu to pick another version.",
        )

    override suspend fun execute(context: CommandContext) {
        val track =
            music.player(context.guild.idLong)?.currentTrack
                ?: return context.reject(checkNotNull(ActionResult.NOTHING_PLAYING.problem()))
        context.defer(isPrivate = true)
        context.reply(Reply(LyricsView.searchResult(lyrics.findFor(track)), isPrivate = true))
    }
}
