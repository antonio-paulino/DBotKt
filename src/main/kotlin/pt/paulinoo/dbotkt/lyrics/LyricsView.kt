package pt.paulinoo.dbotkt.lyrics

import net.dv8tion.jda.api.components.actionrow.ActionRow
import net.dv8tion.jda.api.components.selections.SelectOption
import net.dv8tion.jda.api.components.selections.StringSelectMenu
import net.dv8tion.jda.api.entities.MessageEmbed
import pt.paulinoo.dbotkt.ui.ComponentIds
import pt.paulinoo.dbotkt.ui.EmbedLevel
import pt.paulinoo.dbotkt.ui.Embeds
import pt.paulinoo.dbotkt.ui.View
import pt.paulinoo.dbotkt.ui.toClock
import pt.paulinoo.dbotkt.ui.truncate
import kotlin.time.Duration.Companion.seconds

/** Renders lyrics and the menu to switch between versions. */
object LyricsView {
    private val timestamp = Regex("""^\[\d{1,2}:\d{2}(?:\.\d{1,3})?]\s*""")

    fun searchResult(matches: LyricsMatches): View {
        val best = matches.best ?: return View(Embeds.message(EmbedLevel.WARNING, "No lyrics found for the current track."))
        return View(embed(best), listOf(ActionRow.of(menu(matches.all, best.id))))
    }

    fun embed(lyrics: Lyrics): MessageEmbed {
        val text =
            lyrics.plainLyrics?.takeIf { it.isNotBlank() }
                ?: lyrics.syncedLyrics?.takeIf { it.isNotBlank() }?.let(::withoutTimestamps)
                ?: "No lyrics text available for this version."
        val synced = if (lyrics.hasSynced) " • synced" else ""
        return Embeds.builder(
            level = EmbedLevel.INFO,
            title = "🎤 ${lyrics.trackName} — ${lyrics.artistName}",
            description = text,
            footer = "LRCLIB • ${lyrics.length}$synced",
        ).build()
    }

    internal fun menu(
        versions: List<Lyrics>,
        selectedId: Long,
    ): StringSelectMenu {
        val options =
            versions.distinctBy { it.id }.take(StringSelectMenu.OPTIONS_MAX_AMOUNT).map { version ->
                val details = listOfNotNull(version.length, if (version.hasSynced) "synced" else "plain", version.albumName)
                SelectOption.of(
                    "${version.trackName} — ${version.artistName}".truncate(SelectOption.LABEL_MAX_LENGTH),
                    version.id.toString(),
                )
                    .withDescription(details.joinToString(" • ").truncate(SelectOption.DESCRIPTION_MAX_LENGTH))
                    .withDefault(version.id == selectedId)
            }
        return StringSelectMenu.create(ComponentIds.LYRICS_VERSION)
            .setPlaceholder("Choose a lyrics version")
            .addOptions(options)
            .build()
    }

    private val Lyrics.length: String get() = durationSeconds.seconds.toClock()

    private fun withoutTimestamps(synced: String): String = synced.lineSequence().joinToString("\n") { it.replace(timestamp, "") }.trim()
}
