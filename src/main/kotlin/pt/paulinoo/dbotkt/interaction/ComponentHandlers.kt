package pt.paulinoo.dbotkt.interaction

import net.dv8tion.jda.api.entities.Guild
import pt.paulinoo.dbotkt.access.Access
import pt.paulinoo.dbotkt.access.AccessPolicy
import pt.paulinoo.dbotkt.audio.ActionResult
import pt.paulinoo.dbotkt.audio.EqualizerPreset
import pt.paulinoo.dbotkt.audio.MusicService
import pt.paulinoo.dbotkt.audio.VOLUME_RANGE
import pt.paulinoo.dbotkt.command.help.HelpPages
import pt.paulinoo.dbotkt.lyrics.LrcLibClient
import pt.paulinoo.dbotkt.lyrics.LyricsView
import pt.paulinoo.dbotkt.settings.PrefixResolver
import pt.paulinoo.dbotkt.ui.ComponentIds
import pt.paulinoo.dbotkt.ui.EmbedLevel
import pt.paulinoo.dbotkt.ui.Embeds
import pt.paulinoo.dbotkt.ui.QueueView
import pt.paulinoo.dbotkt.ui.problem
import pt.paulinoo.dbotkt.ui.sendTransient
import kotlin.time.Duration.Companion.seconds

private const val VOLUME_STEP = 10

/** The buttons and equalizer menu under the "now playing" message. */
fun playerControls(music: MusicService): List<ComponentHandler> {
    fun changeVolume(
        guildId: Long,
        step: Int,
    ): ActionResult {
        val player = music.player(guildId) ?: return ActionResult.NO_PLAYER
        return music.setVolume(guildId, (player.volume + step).coerceIn(VOLUME_RANGE))
    }

    fun volumeText(guild: Guild) = "Volume is now ${music.player(guild.idLong)?.volume}%."

    return listOf(
        control(
            ComponentIds.PAUSE,
            action = { music.togglePause(it.idLong) },
            announcement = { if (music.player(it.idLong)?.isPaused == true) "Playback paused." else "Playback resumed." },
        ),
        control(ComponentIds.STOP, { music.stop(it) }) { "Playback stopped." },
        control(ComponentIds.SKIP, { music.skip(it.idLong) }) { "Track skipped." },
        control(ComponentIds.VOLUME_UP, { changeVolume(it.idLong, VOLUME_STEP) }, ::volumeText),
        control(ComponentIds.VOLUME_DOWN, { changeVolume(it.idLong, -VOLUME_STEP) }, ::volumeText),
        control(ComponentIds.SHUFFLE, { music.shuffle(it.idLong) }) { "Queue shuffled." },
        control(ComponentIds.CLEAR_QUEUE, { music.clearQueue(it.idLong) }) { "Queue cleared." },
        control(ComponentIds.LOOP, { music.setLoop(it.idLong, mode = null) }) {
            "Loop mode: **${music.player(it.idLong)?.loopMode?.displayName}**."
        },
        ComponentHandler(ComponentIds.EQUALIZER, Access.VOICE_CONTROL) { call ->
            val preset = call.selection?.let(EqualizerPreset::fromId) ?: return@ComponentHandler
            call.finish(music.setEqualizer(call.guild.idLong, preset))
        },
    )
}

/** Everything that shows information instead of changing playback. */
fun informationControls(
    music: MusicService,
    lyrics: LrcLibClient,
    help: HelpPages,
    access: AccessPolicy,
    prefixes: PrefixResolver,
): List<ComponentHandler> =
    listOf(
        ComponentHandler(ComponentIds.QUEUE, Access.EVERYONE) { call ->
            val player = music.player(call.guild.idLong) ?: return@ComponentHandler call.finish(ActionResult.NO_PLAYER)
            call.event.reply(QueueView.render(player, page = 0).toMessage()).setEphemeral(true).queue()
        },
        ComponentHandler(ComponentIds.QUEUE_PAGE, Access.EVERYONE) { call ->
            val player = music.player(call.guild.idLong) ?: return@ComponentHandler call.finish(ActionResult.NO_PLAYER)
            call.event.editMessage(QueueView.render(player, call.page).toEdit()).queue()
        },
        ComponentHandler(ComponentIds.HELP_PAGE, Access.EVERYONE) { call ->
            val includeAdmin = call.event.message.isEphemeral && access.isBotAdmin(call.event.user)
            val prefix = prefixes.primary(call.event.guild?.idLong)
            call.event.editMessage(help.render(call.page, prefix, includeAdmin).toEdit()).queue()
        },
        ComponentHandler(ComponentIds.LYRICS, Access.EVERYONE) { call ->
            val track =
                music.player(call.guild.idLong)?.currentTrack
                    ?: return@ComponentHandler call.finish(ActionResult.NOTHING_PLAYING)
            call.event.deferReply(true).queue()
            call.event.hook.sendMessage(LyricsView.searchResult(lyrics.findFor(track)).toMessage()).queue()
        },
        ComponentHandler(ComponentIds.LYRICS_VERSION, Access.EVERYONE) { call ->
            val id = call.selection?.toLongOrNull() ?: return@ComponentHandler
            call.event.deferEdit().queue()
            val version = lyrics.getById(id) ?: return@ComponentHandler call.rejectPrivately("That version is no longer available.")
            // Only the text changes; the menu stays, so another version can be picked.
            call.event.hook.editOriginalEmbeds(LyricsView.embed(version)).queue()
        },
        ComponentHandler(ComponentIds.DELETE, Access.EVERYONE) { call ->
            call.event.deferEdit().queue { call.event.hook.deleteOriginal().queue() }
        },
    )

/** A button that performs one player [action] and tells the channel about it. */
private fun control(
    id: String,
    action: (Guild) -> ActionResult,
    announcement: (Guild) -> String,
) = ComponentHandler(id, Access.VOICE_CONTROL) { call ->
    val guild = call.guild
    val result = action(guild)
    call.finish(result)
    if (result == ActionResult.SUCCESS) {
        call.event.messageChannel.sendTransient(Embeds.message(EmbedLevel.INFO, announcement(guild)), 10.seconds)
    }
}

private val ComponentCall.guild: Guild get() = checkNotNull(event.guild) { "This control needs a server" }

/** Acknowledges the interaction, explaining the problem if there was one. */
private fun ComponentCall.finish(result: ActionResult) {
    val problem = result.problem()
    if (problem == null) event.deferEdit().queue() else rejectPrivately(problem)
}
