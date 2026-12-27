package pt.paulinoo.dbotkt.settings

import pt.paulinoo.dbotkt.audio.EqualizerPreset

/** Per-guild, persisted configuration. Null fields fall back to the global defaults. */
data class GuildSettings(
    val prefix: String? = null,
    val volume: Int? = null,
    val equalizer: EqualizerPreset = EqualizerPreset.FLAT,
)
