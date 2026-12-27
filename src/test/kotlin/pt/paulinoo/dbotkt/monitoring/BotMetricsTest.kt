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
        metrics.youtubePlayed(YoutubeBackend.NATIVE)

        val expectedPlays = mapOf(YoutubeBackend.YTDLP to 0L, YoutubeBackend.YTDLP_RETRY to 0L, YoutubeBackend.NATIVE to 1L)
        assertEquals(MetricsSnapshot(tracksPlayed = 2, commandsExecuted = 3, errors = 1, expectedPlays), metrics.snapshot())
    }
}
