package pt.paulinoo.dbotkt.player.listeners

import net.dv8tion.jda.api.events.interaction.component.StringSelectInteractionEvent
import net.dv8tion.jda.api.hooks.ListenerAdapter
import pt.paulinoo.dbotkt.player.VoiceAccess
import pt.paulinoo.dbotkt.player.audio.AudioActionResult
import pt.paulinoo.dbotkt.player.audio.AudioManager
import pt.paulinoo.dbotkt.player.audio.EqualizerPreset

class EqualizerSelectListener(
    private val audioManager: AudioManager,
) : ListenerAdapter() {
    override fun onStringSelectInteraction(event: StringSelectInteractionEvent) {
        if (event.componentId != "equalizer_select") return

        val guild =
            event.guild ?: run {
                event.reply("This component can only be used in a guild.").setEphemeral(true).queue()
                return
            }

        val preset = event.values.firstOrNull()?.let { EqualizerPreset.fromId(it) } ?: return

        VoiceAccess.denialReason(guild, event.member)?.let { reason ->
            event.reply(reason).setEphemeral(true).queue()
            return
        }

        val result = audioManager.setEqualizer(event.channel, guild, preset)
        if (result == AudioActionResult.SUCCESS) {
            event.deferEdit().queue()
        } else {
            event.reply("There is no active player in this server.").setEphemeral(true).queue()
        }
    }
}
