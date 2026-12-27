package pt.paulinoo.dbotkt.command.playback

import net.dv8tion.jda.api.Permission
import net.dv8tion.jda.api.entities.channel.concrete.VoiceChannel
import net.dv8tion.jda.api.entities.channel.middleman.AudioChannel
import pt.paulinoo.dbotkt.access.Access
import pt.paulinoo.dbotkt.audio.LoadResult
import pt.paulinoo.dbotkt.audio.MusicService
import pt.paulinoo.dbotkt.audio.TrackQuery
import pt.paulinoo.dbotkt.command.Command
import pt.paulinoo.dbotkt.command.CommandCategory
import pt.paulinoo.dbotkt.command.CommandContext
import pt.paulinoo.dbotkt.command.CommandOption
import pt.paulinoo.dbotkt.command.CommandSpec
import pt.paulinoo.dbotkt.command.confirm
import pt.paulinoo.dbotkt.command.reject
import pt.paulinoo.dbotkt.ui.EmbedLevel
import pt.paulinoo.dbotkt.ui.link
import pt.paulinoo.dbotkt.ui.truncate

class PlayCommand(private val music: MusicService) : Command {
    override val spec =
        CommandSpec(
            name = "play",
            description = "Play a track, album or playlist, or add it to the queue",
            category = CommandCategory.PLAYBACK,
            options = listOf(CommandOption.Text("query", "A YouTube or Spotify link, or words to search for")),
            access = Access.VOICE_CONTROL,
            details = "Plain text searches YouTube. YouTube and Spotify links work for tracks, albums, artists and playlists.",
        )

    override suspend fun execute(context: CommandContext) {
        val channel =
            context.member?.voiceState?.channel
                ?: return context.reject("You must be in a voice channel to use this command.")
        context.connectionProblem(channel)?.let { return context.reject(it, EmbedLevel.ERROR) }

        context.defer()
        val query = TrackQuery.parse(context.arguments.requireText("query"))
        when (val result = music.play(context.guild, context.channel, channel, query, context.user.idLong)) {
            is LoadResult.Started -> context.confirm("Now playing: ${result.track.link}")
            is LoadResult.Queued -> context.confirm("Added to the queue: ${result.track.link}")
            is LoadResult.PlaylistQueued ->
                context.confirm("Added ${result.trackCount} tracks from **${result.name.truncate(200)}** to the queue.")
            is LoadResult.Failed ->
                context.reject("Could not load that: ${result.reason.truncate(300)}", EmbedLevel.ERROR)
            LoadResult.NoMatches -> context.reject("Nothing was found for that.")
            LoadResult.Cancelled -> context.reject("Playback was stopped before that finished loading.")
        }
    }

    private fun CommandContext.connectionProblem(channel: AudioChannel): String? {
        if (guild.audioManager.isConnected) return null
        val missing =
            listOf(Permission.VIEW_CHANNEL, Permission.VOICE_CONNECT, Permission.VOICE_SPEAK)
                .filterNot { guild.selfMember.hasPermission(channel, it) }
        if (missing.isNotEmpty()) {
            return "I cannot play in ${channel.asMention}. Missing permission: ${missing.joinToString { "**${it.getName()}**" }}."
        }
        val limit = (channel as? VoiceChannel)?.userLimit ?: 0
        val isFull = limit > 0 && channel.members.size >= limit
        // Members who can move others may join a full channel.
        if (isFull && !guild.selfMember.hasPermission(channel, Permission.VOICE_MOVE_OTHERS)) {
            return "${channel.asMention} is full."
        }
        return null
    }
}
