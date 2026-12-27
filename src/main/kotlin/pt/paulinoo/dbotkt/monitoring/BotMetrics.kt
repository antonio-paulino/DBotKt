package pt.paulinoo.dbotkt.monitoring

import java.util.concurrent.atomic.AtomicLong

/** Cumulative, in-memory counters since the process started. */
class BotMetrics {
    private val tracksPlayed = AtomicLong()
    private val commandsExecuted = AtomicLong()
    private val errors = AtomicLong()

    fun trackPlayed() {
        tracksPlayed.incrementAndGet()
    }

    fun commandExecuted() {
        commandsExecuted.incrementAndGet()
    }

    fun errorOccurred() {
        errors.incrementAndGet()
    }

    fun snapshot() = MetricsSnapshot(tracksPlayed.get(), commandsExecuted.get(), errors.get())
}

data class MetricsSnapshot(
    val tracksPlayed: Long,
    val commandsExecuted: Long,
    val errors: Long,
)
