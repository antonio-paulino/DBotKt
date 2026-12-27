package pt.paulinoo.dbotkt.ui

import pt.paulinoo.dbotkt.testing.FakeTrack
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class FormattingTest {
    @Test
    fun formatsClockTimes() {
        assertEquals("0:05", 5.seconds.toClock())
        assertEquals("3:45", (3.minutes + 45.seconds).toClock())
        assertEquals("1:02:03", (1.hours + 2.minutes + 3.seconds).toClock())
        assertEquals("LIVE", FakeTrack("radio", Long.MAX_VALUE, stream = true).clock)
    }

    @Test
    fun parsesClockTimes() {
        assertEquals(90.seconds, parseClock("90"))
        assertEquals(90.seconds, parseClock("1:30"))
        assertEquals(1.hours + 2.minutes + 3.seconds, parseClock("1:02:03"))
        listOf("", "abc", "1:99", "-5", "1:2:3:4").forEach { assertNull(parseClock(it), "'$it' is not a time") }
    }

    @Test
    fun bracketsInTitlesDoNotBreakTheLink() {
        assertEquals("[(HD) song - author](https://example.com/[HD] song)", FakeTrack("[HD] song").link)
    }
}
