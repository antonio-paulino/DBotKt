package pt.paulinoo.dbotkt.access

import net.dv8tion.jda.api.Permission
import net.dv8tion.jda.api.entities.Guild
import net.dv8tion.jda.api.entities.Member
import net.dv8tion.jda.api.entities.UserSnowflake

enum class Access {
    EVERYONE,

    /** Must share the bot's voice channel, or have Manage Server. */
    VOICE_CONTROL,

    /** Must have Manage Server or be a bot admin. */
    SERVER_ADMIN,

    /** Must be listed in ADMIN_IDS. */
    BOT_ADMIN,
}

/** The single place that decides who may use a command or component. */
class AccessPolicy(private val adminIds: Set<Long>) {
    fun isBotAdmin(user: UserSnowflake): Boolean = user.idLong in adminIds

    /** Returns why the action is not allowed, or null when it is. */
    fun denialReason(
        access: Access,
        user: UserSnowflake,
        guild: Guild?,
        member: Member?,
    ): String? =
        when (access) {
            Access.EVERYONE -> null
            Access.VOICE_CONTROL -> voiceDenial(guild, member)
            Access.SERVER_ADMIN ->
                "You need **Manage Server** or be a bot admin to do that."
                    .takeUnless { isBotAdmin(user) || member?.hasPermission(Permission.MANAGE_SERVER) == true }
            Access.BOT_ADMIN -> "You are not allowed to use this command.".takeUnless { isBotAdmin(user) }
        }

    private fun voiceDenial(
        guild: Guild?,
        member: Member?,
    ): String? {
        if (guild == null || member == null) return "This can only be used in a server."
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
