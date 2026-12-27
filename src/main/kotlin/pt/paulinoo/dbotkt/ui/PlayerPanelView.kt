package pt.paulinoo.dbotkt.ui

import com.sedmelluq.discord.lavaplayer.track.AudioTrack
import net.dv8tion.jda.api.components.actionrow.ActionRow
import net.dv8tion.jda.api.components.buttons.Button
import net.dv8tion.jda.api.components.selections.StringSelectMenu
import net.dv8tion.jda.api.entities.MessageEmbed
import net.dv8tion.jda.api.entities.emoji.Emoji
import pt.paulinoo.dbotkt.audio.EqualizerPreset
import pt.paulinoo.dbotkt.audio.GuildPlayer
import pt.paulinoo.dbotkt.audio.requesterId
import pt.paulinoo.dbotkt.audio.totalDurationMs
import java.awt.Color
import kotlin.time.Duration.Companion.milliseconds

/** Renders the "now playing" message with its playback controls. */
object PlayerPanelView {
    // Matches watch?v=ID, youtu.be/ID and shorts/embed/v/live/ID links.
    private val youtubeId =
        Regex("""(?:youtu\.be/|youtube\.com/(?:(?:shorts|embed|v|live)/|\S*[?&]v=))([\w-]{11})""")

    fun render(
        player: GuildPlayer,
        track: AudioTrack,
    ): View = View(embed(player, track), controls(player.equalizer))

    private fun embed(
        player: GuildPlayer,
        track: AudioTrack,
    ): MessageEmbed {
        val embed =
            Embeds.builder(
                level = EmbedLevel.INFO,
                title = if (player.isPaused) "Paused" else "Now Playing",
                description = track.link,
            )
                .setColor(Color.RED)
                .setThumbnail(thumbnail(track.info.uri, track.info.artworkUrl))
                .addField("Duration", track.clock, true)
                .addField("Volume", "${player.volume}%", true)
        track.requesterId?.let { embed.addField("Requested by", "<@$it>", true) }
        embed.addField("Loop Mode", player.loopMode.displayName, true)
            .addField("Equalizer", player.equalizer.displayName, true)

        val queue = player.queueSnapshot()
        if (queue.isNotEmpty()) {
            embed.addField("Queue", "${queue.size} tracks", true)
                .addField("Queue Duration", queue.totalDurationMs().milliseconds.toClock(), true)
                .addField("Next Track", queue.first().label.truncate(MessageEmbed.VALUE_MAX_LENGTH), false)
        }
        return embed.build()
    }

    private fun controls(equalizer: EqualizerPreset): List<ActionRow> {
        val equalizerMenu =
            StringSelectMenu.create(ComponentIds.EQUALIZER).apply {
                EqualizerPreset.entries.forEach { addOption(it.displayName, it.id, Emoji.fromUnicode(it.emoji)) }
                setDefaultValues(equalizer.id)
            }
        return listOf(
            ActionRow.of(
                button(ComponentIds.PAUSE, "U+23EF"),
                button(ComponentIds.STOP, "U+23F9"),
                button(ComponentIds.SKIP, "U+23ED"),
                button(ComponentIds.QUEUE, "U+1F4CB"),
                button(ComponentIds.LYRICS, "U+1F3A4"),
            ),
            ActionRow.of(
                button(ComponentIds.VOLUME_UP, "U+1F50A"),
                button(ComponentIds.VOLUME_DOWN, "U+1F509"),
                button(ComponentIds.SHUFFLE, "U+1F500"),
                button(ComponentIds.LOOP, "U+1F501"),
                button(ComponentIds.CLEAR_QUEUE, "U+1F5D1"),
            ),
            ActionRow.of(equalizerMenu.build()),
        )
    }

    private fun button(
        id: String,
        emoji: String,
    ): Button = Button.secondary(id, Emoji.fromUnicode(emoji))

    /**
     * YouTube tracks use `hqdefault.jpg`, which exists for every video, instead of the artwork URL
     * reported by the source, whose `maxresdefault` size may be missing.
     */
    internal fun thumbnail(
        uri: String?,
        artworkUrl: String?,
    ): String? {
        val videoId = uri?.let { youtubeId.find(it) }?.groupValues?.get(1)
        if (videoId != null) return "https://img.youtube.com/vi/$videoId/hqdefault.jpg"
        return artworkUrl?.takeIf { it.isNotBlank() }
    }
}
