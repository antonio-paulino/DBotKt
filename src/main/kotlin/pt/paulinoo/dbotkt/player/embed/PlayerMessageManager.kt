package pt.paulinoo.dbotkt.player.embed

import net.dv8tion.jda.api.entities.Guild
import net.dv8tion.jda.api.entities.Message
import net.dv8tion.jda.api.entities.channel.middleman.MessageChannel
import net.dv8tion.jda.api.utils.messages.MessageCreateBuilder
import org.slf4j.LoggerFactory
import pt.paulinoo.dbotkt.player.audio.AudioManager

object PlayerMessageManager {
    private val logger = LoggerFactory.getLogger(PlayerMessageManager::class.java)
    private val lock = Any()
    private val playerMessages = mutableMapOf<Long, Message>()
    private val pendingCreates = mutableMapOf<Long, Long>()
    private val pendingRefreshes = mutableSetOf<Long>()
    private val versions = mutableMapOf<Long, Long>()

    fun sendOrUpdatePlayerMessage(
        channel: MessageChannel,
        guild: Guild,
        audioManager: AudioManager,
    ) {
        val guildId = guild.idLong
        val existing: Message?
        val version: Long
        synchronized(lock) {
            existing = playerMessages[guildId]
            version = versions[guildId] ?: 0L
            if (existing == null) {
                if (pendingCreates.containsKey(guildId)) {
                    pendingRefreshes.add(guildId)
                    return
                }
                pendingCreates[guildId] = version
            }
        }

        val embed = PlayerEmbed.createPlayerEmbed(guild, audioManager)
        val buttons = PlayerEmbed.createPlayerComponents(guild, audioManager)
        if (existing == null) {
            createMessage(channel, guild, audioManager, version, embed, buttons)
            return
        }

        existing.editMessageEmbeds(embed)
            .setComponents(*buttons)
            .queue(
                { updated ->
                    synchronized(lock) {
                        if ((versions[guildId] ?: 0L) == version) playerMessages[guildId] = updated
                    }
                },
                { error ->
                    logger.warn("Failed to edit player message: {}", error.message)
                    val shouldRecreate =
                        synchronized(lock) {
                            if (playerMessages[guildId] === existing && (versions[guildId] ?: 0L) == version) {
                                playerMessages.remove(guildId)
                                if (!pendingCreates.containsKey(guildId)) {
                                    pendingCreates[guildId] = version
                                    true
                                } else {
                                    false
                                }
                            } else {
                                false
                            }
                        }
                    if (shouldRecreate) createMessage(channel, guild, audioManager, version, embed, buttons)
                },
            )
    }

    private fun createMessage(
        channel: MessageChannel,
        guild: Guild,
        audioManager: AudioManager,
        version: Long,
        embed: net.dv8tion.jda.api.entities.MessageEmbed,
        buttons: Array<net.dv8tion.jda.api.components.actionrow.ActionRow>,
    ) {
        val guildId = guild.idLong
        val message = MessageCreateBuilder().setEmbeds(embed).setComponents(*buttons).build()
        channel.sendMessage(message).queue(
            { sent ->
                var refresh = false
                val keep =
                    synchronized(lock) {
                        if (pendingCreates[guildId] == version) pendingCreates.remove(guildId)
                        if ((versions[guildId] ?: 0L) == version) {
                            playerMessages[guildId] = sent
                            refresh = pendingRefreshes.remove(guildId)
                            true
                        } else {
                            false
                        }
                    }
                if (!keep) {
                    sent.delete().queue()
                } else if (refresh) {
                    sendOrUpdatePlayerMessage(channel, guild, audioManager)
                }
            },
            { error ->
                synchronized(lock) {
                    if (pendingCreates[guildId] == version) pendingCreates.remove(guildId)
                }
                logger.warn("Failed to send player message: {}", error.message)
            },
        )
    }

    fun removePlayerMessage(guild: Guild) {
        val message =
            synchronized(lock) {
                val id = guild.idLong
                versions[id] = (versions[id] ?: 0L) + 1
                pendingCreates.remove(id)
                pendingRefreshes.remove(id)
                playerMessages.remove(id)
            }
        message?.delete()?.queue(null) { error -> logger.debug("Could not delete player message: {}", error.message) }
    }
}
