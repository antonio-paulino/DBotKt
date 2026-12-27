package pt.paulinoo.dbotkt.app

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import net.dv8tion.jda.api.events.guild.voice.GuildVoiceUpdateEvent
import org.slf4j.LoggerFactory
import pt.paulinoo.dbotkt.audio.GuildPlayer
import pt.paulinoo.dbotkt.audio.MusicService
import kotlin.time.Duration.Companion.seconds

/** Stops playback when nobody is listening or when the bot was removed from its channel. */
class VoiceChannelMonitor(
    private val music: MusicService,
    private val scope: CoroutineScope,
) {
    private val logger = LoggerFactory.getLogger(VoiceChannelMonitor::class.java)

    fun handle(event: GuildVoiceUpdateEvent) {
        val guild = event.guild
        val botChannel = guild.selfMember.voiceState?.channel
        if (botChannel != null) {
            if (botChannel.members.all { it.user.isBot }) music.stop(guild)
            return
        }

        val botWasRemoved = event.member == guild.selfMember
        val player = music.player(guild.idLong)
        if (botWasRemoved && player != null) scope.launch { stopUnlessReconnected(player) }
    }

    /** Waits briefly, since JDA may be reconnecting or a new request may be bringing the bot back. */
    private suspend fun stopUnlessReconnected(player: GuildPlayer) {
        delay(RECONNECT_GRACE)
        val guild = player.guild
        val stillGone = guild.selfMember.voiceState?.channel == null
        if (stillGone && music.player(guild.idLong) === player) {
            logger.info("The bot was removed from voice in guild {}; closing its player", guild.id)
            music.stop(guild)
        }
    }

    private companion object {
        val RECONNECT_GRACE = 5.seconds
    }
}
