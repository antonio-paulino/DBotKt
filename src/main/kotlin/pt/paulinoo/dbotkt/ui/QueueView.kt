package pt.paulinoo.dbotkt.ui

import net.dv8tion.jda.api.components.actionrow.ActionRow
import net.dv8tion.jda.api.entities.MessageEmbed
import pt.paulinoo.dbotkt.audio.GuildPlayer
import pt.paulinoo.dbotkt.audio.totalDurationMs
import kotlin.time.Duration.Companion.milliseconds

/** Renders the queue, one page at a time. */
object QueueView {
    private const val TRACKS_PER_PAGE = 10

    /** Shows a zero-based [page], or the closest one that exists. */
    fun render(
        player: GuildPlayer,
        page: Int,
    ): View {
        val queue = player.queueSnapshot()
        val pages = queue.chunked(TRACKS_PER_PAGE)
        val pageCount = pages.size.coerceAtLeast(1)
        val current = page.coerceIn(0, pageCount - 1)

        val embed =
            Embeds.builder(
                level = EmbedLevel.INFO,
                title = "Queue [Page ${current + 1}/$pageCount]",
                description = if (queue.isEmpty()) "The queue is empty." else null,
                footer = "${queue.size} tracks • ${queue.totalDurationMs().milliseconds.toClock()}",
            )
        pages.getOrNull(current)?.forEachIndexed { index, track ->
            val position = current * TRACKS_PER_PAGE + index + 1
            embed.addField(
                "$position. ${track.info.title}".truncate(MessageEmbed.TITLE_MAX_LENGTH),
                // Not the field's own limit: ten of those would exceed what a whole embed may hold.
                "by ${track.info.author} [${track.clock}]".truncate(MessageEmbed.TITLE_MAX_LENGTH),
                false,
            )
        }
        return View(embed.build(), listOf(ActionRow.of(pageButtons(ComponentIds.QUEUE_PAGE, current, pageCount))))
    }
}
