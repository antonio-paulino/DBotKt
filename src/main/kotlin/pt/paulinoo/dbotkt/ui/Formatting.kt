package pt.paulinoo.dbotkt.ui

import com.sedmelluq.discord.lavaplayer.track.AudioTrack
import net.dv8tion.jda.api.utils.MarkdownSanitizer
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

fun String.truncate(max: Int): String = if (length <= max) this else take(max - 1) + "…"

/** Formats as `m:ss`, or `h:mm:ss` from one hour up. */
fun Duration.toClock(): String =
    toComponents { hours, minutes, seconds, _ ->
        if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds) else "%d:%02d".format(minutes, seconds)
    }

/** Reads `90`, `1:30` or `1:02:03`; returns null for anything else. */
fun parseClock(text: String): Duration? {
    val parts = text.trim().split(":").map { it.toIntOrNull()?.takeIf { part -> part >= 0 } ?: return null }
    // Only the first part may exceed 59, as in "90" or "75:00".
    if (parts.size > 3 || parts.drop(1).any { it > 59 }) return null
    val units = listOf(1.seconds, 1.minutes, 1.hours)
    return parts.reversed().zip(units) { part, unit -> unit * part }.fold(Duration.ZERO, Duration::plus)
}

val AudioTrack.clock: String
    get() = if (info.isStream) "LIVE" else duration.milliseconds.toClock()

/** `title - author`, safe to place inside Markdown. */
val AudioTrack.label: String
    get() = MarkdownSanitizer.escape("${info.title} - ${info.author}")

/** The [label] linking to the track's page when it has one. */
val AudioTrack.link: String
    get() {
        val uri = info.uri?.takeIf { it.startsWith("http") } ?: return label
        // Square brackets in the title would end the link text early.
        return "[${label.replace("[", "(").replace("]", ")")}]($uri)"
    }
