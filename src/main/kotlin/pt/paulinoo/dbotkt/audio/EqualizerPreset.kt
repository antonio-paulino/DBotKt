package pt.paulinoo.dbotkt.audio

/** How strongly Lavaplayer applies a band gain. */
private const val GAIN_SCALE = 4

/**
 * Equalizer presets backed by Lavaplayer's native 15-band PCM equalizer.
 *
 * Each preset describes its [shape] with one gain per band, in Lavaplayer's band order: 25, 40, 63,
 * 100, 160, 250, 400, 630, 1000, 1600, 2500, 4000, 6300, 10000 and 16000 Hz. A band is multiplied
 * by `1 + 4 * gain`, so 0.25 doubles it.
 *
 * [FLAT] is a no-op: the filter is bypassed entirely, so default playback has no added CPU cost.
 */
enum class EqualizerPreset(
    val displayName: String,
    val emoji: String,
    val description: String,
    private val shape: FloatArray,
) {
    FLAT(
        "Flat",
        "U+1F3B5",
        "No effect; the equalizer is bypassed",
        floatArrayOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
    ),
    BASS_BOOST(
        "Bass Boost",
        "U+1F50A",
        "Enhanced low frequencies",
        floatArrayOf(0.22f, 0.20f, 0.18f, 0.14f, 0.08f, 0.02f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
    ),
    TREBLE_BOOST(
        "Treble Boost",
        "U+2728",
        "Enhanced high frequencies",
        floatArrayOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0.04f, 0.07f, 0.10f, 0.14f, 0.18f, 0.20f, 0.22f),
    ),
    POP(
        "Pop",
        "U+1F3A4",
        "Tuned for pop and vocals",
        floatArrayOf(-0.02f, -0.01f, 0f, 0.02f, 0.06f, 0.09f, 0.08f, 0.05f, 0.01f, -0.01f, -0.01f, 0.01f, 0.03f, 0.04f, 0.05f),
    ),
    ROCK(
        "Rock",
        "U+1F3B8",
        "Boosted lows and highs for rock and metal",
        floatArrayOf(0.12f, 0.09f, 0.06f, 0.03f, 0f, -0.03f, -0.05f, -0.02f, 0.01f, 0.04f, 0.07f, 0.09f, 0.11f, 0.12f, 0.13f),
    ),
    JAZZ(
        "Jazz",
        "U+1F3B7",
        "Warm, balanced tone",
        floatArrayOf(0.07f, 0.05f, 0.03f, 0.02f, 0.01f, -0.01f, -0.02f, -0.01f, 0.01f, 0.02f, 0.03f, 0.04f, 0.05f, 0.05f, 0.04f),
    ),
    CLASSICAL(
        "Classical",
        "U+1F3BB",
        "Gentle low-end boost for orchestral music",
        floatArrayOf(0.06f, 0.05f, 0.04f, 0.03f, 0.01f, 0f, 0f, 0f, 0f, -0.01f, -0.02f, -0.03f, -0.04f, -0.05f, -0.06f),
    ),
    LOUDNESS(
        "Loudness",
        "U+1F525",
        "V-shaped curve for maximum punch",
        floatArrayOf(0.15f, 0.12f, 0.08f, 0.04f, 0f, -0.03f, -0.05f, -0.03f, 0f, 0.04f, 0.08f, 0.11f, 0.13f, 0.14f, 0.15f),
    ),
    ;

    /**
     * What the equalizer is given: the [shape] lowered until its strongest band is left as it was.
     * Music is mastered close to the maximum level, so raising any band would clip and distort it.
     */
    val gains: FloatArray =
        shape.maxOf(::multiplier).let { strongest ->
            FloatArray(shape.size) { band -> (multiplier(shape[band]) / strongest - 1) / GAIN_SCALE }
        }

    /** Stable lowercase identifier used in component ids and text commands. */
    val id: String get() = name.lowercase()

    private fun multiplier(gain: Float): Float = 1 + GAIN_SCALE * gain

    companion object {
        fun fromId(value: String): EqualizerPreset? {
            val normalized = value.trim().lowercase()
            return entries.firstOrNull {
                it.id == normalized || it.displayName.equals(value.trim(), ignoreCase = true)
            }
        }
    }
}
