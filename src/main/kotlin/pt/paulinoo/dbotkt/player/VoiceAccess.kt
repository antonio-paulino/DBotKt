package pt.paulinoo.dbotkt.player

import net.dv8tion.jda.api.Permission
import net.dv8tion.jda.api.entities.Guild
import net.dv8tion.jda.api.entities.Member

/** Shared policy for every command and component that mutates voice playback. */
object VoiceAccess {
    fun denialReason(
        guild: Guild,
        member: Member?,
    ): String? {
        if (member == null) return "This control can only be used in a server."
        if (member.hasPermission(Permission.MANAGE_SERVER)) return null

        val memberChannel =
            member.voiceState?.channel
                ?: return "You must be in a voice channel to control playback."
        val botChannel = guild.selfMember.voiceState?.channel
        if (botChannel != null && botChannel.idLong != memberChannel.idLong) {
            return "You must be in the same voice channel as the bot to control playback."
        }
        return null
    }
}
