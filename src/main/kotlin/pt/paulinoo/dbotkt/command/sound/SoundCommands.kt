package pt.paulinoo.dbotkt.command.sound

import pt.paulinoo.dbotkt.access.Access
import pt.paulinoo.dbotkt.audio.EqualizerPreset
import pt.paulinoo.dbotkt.audio.MusicService
import pt.paulinoo.dbotkt.audio.VOLUME_RANGE
import pt.paulinoo.dbotkt.command.Choice
import pt.paulinoo.dbotkt.command.Command
import pt.paulinoo.dbotkt.command.CommandCategory
import pt.paulinoo.dbotkt.command.CommandContext
import pt.paulinoo.dbotkt.command.CommandOption
import pt.paulinoo.dbotkt.command.CommandSpec
import pt.paulinoo.dbotkt.command.PlayerActionCommand
import pt.paulinoo.dbotkt.lyrics.LrcLibClient

fun soundCommands(
    music: MusicService,
    lyrics: LrcLibClient,
): List<Command> =
    listOf(
        PlayerActionCommand(
            spec =
                CommandSpec(
                    name = "volume",
                    description = "Set the volume, from 0 to 200",
                    category = CommandCategory.SOUND,
                    options = listOf(LEVEL),
                    access = Access.VOICE_CONTROL,
                    details = "Remembered for this server.",
                ),
            action = { music.setVolume(it.guild.idLong, it.arguments.requireNumber(LEVEL.name)) },
            confirmation = { "Volume set to ${it.arguments.requireNumber(LEVEL.name)}%." },
        ),
        PlayerActionCommand(
            spec =
                CommandSpec(
                    name = "eq",
                    description = "Apply an equalizer preset",
                    category = CommandCategory.SOUND,
                    options = listOf(PRESET),
                    aliases = listOf("equalizer"),
                    access = Access.VOICE_CONTROL,
                    details = "Remembered for this server, and also available in the player's menu.",
                ),
            action = { music.setEqualizer(it.guild.idLong, it.preset()) },
            confirmation = { "Equalizer preset set to **${it.preset().displayName}**." },
        ),
        LyricsCommand(music, lyrics),
    )

private val LEVEL = CommandOption.Number("level", "Volume level", VOLUME_RANGE)
private val PRESET =
    CommandOption.Text("preset", "The preset to apply", choices = EqualizerPreset.entries.map { Choice(it.id, it.displayName) })

private fun CommandContext.preset(): EqualizerPreset = checkNotNull(EqualizerPreset.fromId(arguments.requireText(PRESET.name)))
