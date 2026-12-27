package pt.paulinoo.dbotkt.ui

import net.dv8tion.jda.api.entities.Message
import net.dv8tion.jda.api.entities.channel.middleman.MessageChannel
import net.dv8tion.jda.api.exceptions.ErrorHandler
import net.dv8tion.jda.api.exceptions.ErrorResponseException
import net.dv8tion.jda.api.requests.ErrorResponse
import org.slf4j.LoggerFactory
import pt.paulinoo.dbotkt.audio.GuildPlayer
import pt.paulinoo.dbotkt.audio.PlayerListener
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration

/** Keeps one up-to-date "now playing" message per server. */
class PlayerPanelManager : PlayerListener {
    private val panels = ConcurrentHashMap<Long, Panel>()

    override fun onPlayerChanged(player: GuildPlayer) {
        if (player.currentTrack == null) return
        panels.compute(player.guild.idLong) { _, existing ->
            existing?.takeIf { it.player === player } ?: Panel(player).also { existing?.close() }
        }?.refresh()
    }

    override fun onQueueFinished(
        player: GuildPlayer,
        idleTimeout: Duration,
    ) = remove(player)

    override fun onPlayerClosed(player: GuildPlayer) = remove(player)

    /** Sends the panel again at the bottom of [channel], replacing the old one. */
    fun moveTo(
        player: GuildPlayer,
        channel: MessageChannel,
    ) {
        remove(player)
        player.channel = channel
        onPlayerChanged(player)
    }

    private fun remove(player: GuildPlayer) {
        panels.computeIfPresent(player.guild.idLong) { _, panel ->
            if (panel.player === player) null.also { panel.close() } else panel
        }
    }

    /**
     * One panel message. At most one request is in flight; changes that arrive meanwhile are merged
     * into a single follow-up edit, so pressing buttons quickly does not run into rate limits.
     */
    private class Panel(val player: GuildPlayer) {
        private var message: Message? = null
        private var inFlight = false
        private var outdated = false
        private var closed = false

        fun refresh() {
            synchronized(this) {
                if (closed) return
                if (inFlight) {
                    outdated = true
                    return
                }
                inFlight = true
            }
            send()
        }

        fun close() {
            val shown =
                synchronized(this) {
                    closed = true
                    message.also { message = null }
                }
            shown?.let(::delete)
        }

        private fun send() {
            val track = player.currentTrack ?: return finish(null)
            val current = synchronized(this) { message }
            try {
                val view = PlayerPanelView.render(player, track)
                if (current == null) {
                    player.channel.sendMessage(view.toMessage()).queue(::finish, ::fail)
                } else {
                    current.editMessage(view.toEdit()).queue(::finish, ::fail)
                }
            } catch (e: Exception) {
                fail(e)
            }
        }

        private fun finish(sent: Message?) {
            var orphan: Message? = null
            val sendAgain =
                synchronized(this) {
                    if (closed) {
                        orphan = sent
                    } else if (sent != null) {
                        message = sent
                    }
                    inFlight = outdated && !closed
                    outdated = false
                    inFlight
                }
            orphan?.let(::delete)
            if (sendAgain) send()
        }

        private fun fail(error: Throwable) {
            val deletedByUser = (error as? ErrorResponseException)?.errorResponse == ErrorResponse.UNKNOWN_MESSAGE
            if (deletedByUser) {
                synchronized(this) {
                    message = null
                    outdated = true
                }
            } else {
                logger.warn("Could not update the player message in guild {}: {}", player.guild.id, error.message)
            }
            finish(null)
        }

        private fun delete(message: Message) = message.delete().queue(null, ErrorHandler().ignore(ErrorResponse.UNKNOWN_MESSAGE))
    }

    private companion object {
        val logger = LoggerFactory.getLogger(PlayerPanelManager::class.java)
    }
}
