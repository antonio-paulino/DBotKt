package pt.paulinoo.dbotkt.access

import net.dv8tion.jda.api.Permission
import net.dv8tion.jda.api.entities.Guild
import net.dv8tion.jda.api.entities.GuildVoiceState
import net.dv8tion.jda.api.entities.Member
import net.dv8tion.jda.api.entities.SelfMember
import net.dv8tion.jda.api.entities.UserSnowflake
import net.dv8tion.jda.api.entities.channel.unions.AudioChannelUnion
import pt.paulinoo.dbotkt.testing.stub
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class AccessPolicyTest {
    private val policy = AccessPolicy(setOf(1L))
    private val admin = UserSnowflake.fromId(1)
    private val other = UserSnowflake.fromId(2)

    private fun voiceIn(channelId: Long?): GuildVoiceState =
        stub { method, _ ->
            if (method == "getChannel" && channelId != null) {
                stub<AudioChannelUnion> { name, _ -> if (name == "getIdLong") channelId else null }
            } else {
                null
            }
        }

    private fun member(
        channelId: Long?,
        managesServer: Boolean = false,
    ): Member =
        stub { method, args ->
            when (method) {
                "getVoiceState" -> voiceIn(channelId)
                "hasPermission" -> managesServer && (args.first() as Array<*>).contentEquals(arrayOf(Permission.MANAGE_SERVER))
                else -> null
            }
        }

    private fun guild(botChannelId: Long?): Guild =
        stub { method, _ ->
            if (method == "getSelfMember") {
                stub<SelfMember> { name, _ -> if (name == "getVoiceState") voiceIn(botChannelId) else null }
            } else {
                null
            }
        }

    private fun voiceDenial(
        botChannelId: Long?,
        member: Member?,
    ) = policy.denialReason(Access.VOICE_CONTROL, other, guild(botChannelId), member)

    @Test
    fun voiceControlNeedsTheBotsChannel() {
        assertNull(voiceDenial(botChannelId = null, member(channelId = 5)))
        assertNull(voiceDenial(botChannelId = 5, member(channelId = 5)))
        assertNotNull(voiceDenial(botChannelId = 5, member(channelId = 6)))
        assertNotNull(voiceDenial(botChannelId = 5, member(channelId = null)))
        assertNotNull(voiceDenial(botChannelId = 5, member = null))
    }

    @Test
    fun manageServerMayControlFromAnywhere() {
        assertNull(voiceDenial(botChannelId = 5, member(channelId = null, managesServer = true)))
    }

    @Test
    fun adminLevels() {
        assertNull(policy.denialReason(Access.BOT_ADMIN, admin, null, null))
        assertNotNull(policy.denialReason(Access.BOT_ADMIN, other, null, member(null, managesServer = true)))
        assertNull(policy.denialReason(Access.SERVER_ADMIN, admin, null, null))
        assertNull(policy.denialReason(Access.SERVER_ADMIN, other, null, member(null, managesServer = true)))
        assertNotNull(policy.denialReason(Access.SERVER_ADMIN, other, null, member(null)))
    }
}
