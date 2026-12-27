package pt.paulinoo.dbotkt.monitoring

import kotlin.test.Test
import kotlin.test.assertEquals

class BotMetricsTest {
    @Test
    fun countsEachKindOfEvent() {
        val metrics = BotMetrics()
        repeat(3) { metrics.commandExecuted() }
        repeat(2) { metrics.trackPlayed() }
        metrics.errorOccurred()
        assertEquals(MetricsSnapshot(tracksPlayed = 2, commandsExecuted = 3, errors = 1), metrics.snapshot())
    }
}
