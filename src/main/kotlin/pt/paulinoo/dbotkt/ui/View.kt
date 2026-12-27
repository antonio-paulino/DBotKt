package pt.paulinoo.dbotkt.ui

import net.dv8tion.jda.api.components.actionrow.ActionRow
import net.dv8tion.jda.api.entities.MessageEmbed
import net.dv8tion.jda.api.utils.messages.MessageCreateBuilder
import net.dv8tion.jda.api.utils.messages.MessageCreateData
import net.dv8tion.jda.api.utils.messages.MessageEditData

/** What a message shows: one embed and its controls. */
data class View(val embed: MessageEmbed, val rows: List<ActionRow> = emptyList()) {
    fun toMessage(): MessageCreateData = MessageCreateBuilder().setEmbeds(embed).setComponents(rows).build()

    fun toEdit(): MessageEditData = MessageEditData.fromCreateData(toMessage())
}
