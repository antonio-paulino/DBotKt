package pt.paulinoo.dbotkt.ui

import net.dv8tion.jda.api.entities.Message
import net.dv8tion.jda.api.entities.channel.middleman.MessageChannel
import net.dv8tion.jda.api.requests.restaction.AuditableRestAction
import net.dv8tion.jda.api.requests.restaction.MessageCreateAction
import net.dv8tion.jda.api.requests.restaction.MessageEditAction
import pt.paulinoo.dbotkt.audio.GuildPlayer
import pt.paulinoo.dbotkt.testing.FakeAudioPlayer
import pt.paulinoo.dbotkt.testing.FakeGuild
import pt.paulinoo.dbotkt.testing.FakeTrack
import pt.paulinoo.dbotkt.testing.stub
import java.util.function.Consumer
import kotlin.test.Test
import kotlin.test.assertEquals

class PlayerPanelManagerTest {
    private val requests = mutableListOf<String>()
    private val pending = ArrayDeque<Consumer<Message>>()

    private val message: Message =
        stub { method, _ ->
            when (method) {
                "editMessage" -> stub<MessageEditAction> { action, args -> capture("edit", action, args) }
                "delete" -> stub<AuditableRestAction<Void>> { action, _ -> if (action == "queue") requests += "delete" else null }
                else -> null
            }
        }
    private val channel: MessageChannel =
        stub { method, _ ->
            if (method == "sendMessage") stub<MessageCreateAction> { action, args -> capture("send", action, args) } else null
        }

    private val manager = PlayerPanelManager()
    private val player =
        GuildPlayer(FakeGuild().guild, channel, FakeAudioPlayer()).apply { enqueue(listOf(FakeTrack("a"))) }

    @Suppress("UNCHECKED_CAST")
    private fun capture(
        request: String,
        method: String,
        args: List<Any?>,
    ): Any? {
        if (method == "queue") {
            requests += request
            pending += args[0] as Consumer<Message>
        }
        return null
    }

    private fun completeRequest() = pending.removeFirst().accept(message)

    @Test
    fun burstsOfChangesBecomeOneFollowUpEdit() {
        repeat(10) { manager.onPlayerChanged(player) }
        assertEquals(listOf("send"), requests)
        completeRequest()
        assertEquals(listOf("send", "edit"), requests)
        completeRequest()
        assertEquals(listOf("send", "edit"), requests)
    }

    @Test
    fun closingWhileSendingDeletesTheLateMessage() {
        manager.onPlayerChanged(player)
        manager.onPlayerClosed(player)
        completeRequest()
        assertEquals(listOf("send", "delete"), requests)
    }

    @Test
    fun movingThePanelReplacesTheOldMessage() {
        manager.onPlayerChanged(player)
        completeRequest()
        manager.moveTo(player, channel)
        assertEquals(listOf("send", "delete", "send"), requests)
    }
}
