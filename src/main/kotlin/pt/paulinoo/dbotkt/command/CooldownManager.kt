package pt.paulinoo.dbotkt.command

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.time.Duration
import kotlin.time.Duration.Companion.nanoseconds

/** Limits how often one user can repeat the same command. */
class CooldownManager(private val cooldown: Duration) {
    private data class Key(val userId: Long, val command: String)

    private val lastUse = ConcurrentHashMap<Key, Long>()
    private val calls = AtomicLong()

    /**
     * Records a use and returns zero when the command may run; otherwise returns how long the
     * user still has to wait.
     */
    fun tryAcquire(
        userId: Long,
        command: String,
    ): Duration {
        if (!cooldown.isPositive()) return Duration.ZERO

        val now = System.nanoTime()
        var remaining = Duration.ZERO
        lastUse.compute(Key(userId, command)) { _, last ->
            val elapsed = if (last == null) cooldown else (now - last).nanoseconds
            if (last != null && elapsed < cooldown) {
                remaining = cooldown - elapsed
                last
            } else {
                now
            }
        }

        if (calls.incrementAndGet() % CLEANUP_INTERVAL == 0L) {
            lastUse.values.removeIf { (now - it).nanoseconds >= cooldown }
        }
        return remaining
    }

    private companion object {
        const val CLEANUP_INTERVAL = 1_024L
    }
}
