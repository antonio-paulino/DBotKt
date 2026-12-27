package pt.paulinoo.dbotkt.audio

import com.sedmelluq.discord.lavaplayer.filter.FloatPcmAudioFilter
import com.sedmelluq.discord.lavaplayer.filter.equalizer.Equalizer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertTrue

class EqualizerPresetTest {
    @Test
    fun noPresetDistortsLoudMusic() {
        for (preset in EqualizerPreset.entries) {
            for (frequency in BANDS) {
                val peak = peakAfter(preset, frequency)
                assertTrue(peak < 0.99f, "${preset.id} raises a loud $frequency Hz tone to $peak")
            }
        }
    }

    @Test
    fun bassBoostStillFavoursTheBass() {
        val bass = peakAfter(EqualizerPreset.BASS_BOOST, 40)
        val voice = peakAfter(EqualizerPreset.BASS_BOOST, 1000)

        assertTrue(bass > voice * 1.6f, "bass $bass, voice $voice")
    }

    /** The loudest sample Lavaplayer's real equalizer gives for a tone at 95% of the maximum level. */
    private fun peakAfter(
        preset: EqualizerPreset,
        frequency: Int,
    ): Float {
        var peak = 0f
        val output =
            object : FloatPcmAudioFilter {
                override fun process(
                    input: Array<FloatArray>,
                    offset: Int,
                    length: Int,
                ) {
                    for (index in offset until offset + length) peak = maxOf(peak, abs(input[0][index]))
                }

                override fun seekPerformed(
                    requestedTime: Long,
                    providedTime: Long,
                ) = Unit

                override fun flush() = Unit

                override fun close() = Unit
            }
        val tone = FloatArray(SAMPLE_RATE) { (0.95 * sin(2 * PI * frequency * it / SAMPLE_RATE)).toFloat() }
        val equalizer = Equalizer(1, output, preset.gains.copyOf())
        // The filters need a moment to settle after the sudden start, which music does not have.
        equalizer.process(arrayOf(tone.copyOf()), 0, SAMPLE_RATE)
        peak = 0f
        equalizer.process(arrayOf(tone), 0, SAMPLE_RATE)
        return peak
    }

    private companion object {
        const val SAMPLE_RATE = 48_000
        val BANDS = listOf(25, 40, 63, 100, 160, 250, 400, 630, 1000, 1600, 2500, 4000, 6300, 10_000, 16_000)
    }
}
