package pt.paulinoo.dbotkt.commands.player

import net.dv8tion.jda.api.events.message.MessageReceivedEvent
import pt.paulinoo.dbotkt.embed.Embed
import pt.paulinoo.dbotkt.embed.EmbedLevel
import pt.paulinoo.dbotkt.player.audio.AudioActionResult
import java.util.concurrent.TimeUnit

internal fun replyWithAudioResult(
    event: MessageReceivedEvent,
    result: AudioActionResult,
    successMessage: String,
) {
    val message =
        when (result) {
            AudioActionResult.SUCCESS -> successMessage
            AudioActionResult.NO_PLAYER -> "There is no active player in this server."
            AudioActionResult.NOTHING_PLAYING -> "Nothing is currently playing."
            AudioActionResult.EMPTY_QUEUE -> "The queue is empty."
            AudioActionResult.INVALID_POSITION -> "That queue position is not valid."
        }
    val level = if (result == AudioActionResult.SUCCESS) EmbedLevel.INFO else EmbedLevel.WARNING
    event.channel.sendMessageEmbeds(Embed.create(level, message).build()).queue { sent ->
        sent.delete().queueAfter(10, TimeUnit.SECONDS)
    }
}
