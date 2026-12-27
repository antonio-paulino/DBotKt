package pt.paulinoo.dbotkt.ui

import net.dv8tion.jda.api.EmbedBuilder
import net.dv8tion.jda.api.entities.MessageEmbed
import java.awt.Color
import java.time.Instant

enum class EmbedLevel(val color: Color) {
    ERROR(Color(0xED4245)),
    SUCCESS(Color(0x57F287)),
    INFO(Color(0x5865F2)),
    WARNING(Color(0xFEE75C)),
}

object Embeds {
    /** A plain one-message embed. */
    fun message(
        level: EmbedLevel,
        text: String,
        title: String? = null,
    ): MessageEmbed = builder(level, title, text).build()

    fun builder(
        level: EmbedLevel,
        title: String? = null,
        description: String? = null,
        footer: String? = null,
    ): EmbedBuilder =
        EmbedBuilder()
            .setColor(level.color)
            .setTitle(title?.truncate(MessageEmbed.TITLE_MAX_LENGTH))
            .setDescription(description?.truncate(MessageEmbed.DESCRIPTION_MAX_LENGTH))
            .setFooter(footer?.truncate(MessageEmbed.TEXT_MAX_LENGTH))
            .setTimestamp(Instant.now())
}
