package pt.paulinoo.dbotkt.ui

import net.dv8tion.jda.api.components.buttons.Button
import net.dv8tion.jda.api.entities.emoji.Emoji

/**
 * Identifiers of the buttons and menus the bot sends. An id may carry an argument after a colon,
 * for example `queue_page:2`.
 */
object ComponentIds {
    const val PAUSE = "pause_button"
    const val STOP = "stop_button"
    const val SKIP = "skip_button"
    const val QUEUE = "queue_button"
    const val LYRICS = "lyrics_button"
    const val VOLUME_UP = "volume_up_button"
    const val VOLUME_DOWN = "volume_down_button"
    const val SHUFFLE = "shuffle_button"
    const val LOOP = "loop_button"
    const val CLEAR_QUEUE = "clear_queue_button"
    const val EQUALIZER = "equalizer_select"
    const val LYRICS_VERSION = "lyrics_select"
    const val QUEUE_PAGE = "queue_page"
    const val HELP_PAGE = "help_page"
    const val DELETE = "button_delete"
}

/** Previous, next and close buttons for a zero-based [page] out of [pageCount]. */
fun pageButtons(
    id: String,
    page: Int,
    pageCount: Int,
): List<Button> =
    buildList {
        if (page > 0) add(Button.secondary("$id:${page - 1}", Emoji.fromUnicode("U+2B05")))
        if (page < pageCount - 1) add(Button.secondary("$id:${page + 1}", Emoji.fromUnicode("U+27A1")))
        add(Button.secondary(ComponentIds.DELETE, Emoji.fromUnicode("U+274C")))
    }
