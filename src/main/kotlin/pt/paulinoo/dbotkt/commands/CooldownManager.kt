package pt.paulinoo.dbotkt.commands

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/** Per-user, per-command cooldown to throttle command spam. */
class CooldownManager(private val cooldownMillis: Long) {
    private val lastUse = ConcurrentHashMap<String, Long>()
    private val checks = AtomicLong()
    private val cooldownNanos = TimeUnit.MILLISECONDS.toNanos(cooldownMillis.coerceAtLeast(0))

    /**
     * Returns the remaining cooldown in milliseconds (0 when the command may run). When it
     * returns 0 the use is recorded, starting a fresh cooldown window.
     */
    fun check(
        userId: String,
        command: String,
    ): Long {
        if (cooldownMillis <= 0) return 0

        val key = "$userId:$command"
        val now = System.nanoTime()
        var remainingNanos = 0L
        lastUse.compute(key) { _, last ->
            if (last != null && now - last < cooldownNanos) {
                remainingNanos = cooldownNanos - (now - last)
                last
            } else {
                now
            }
        }

        if (checks.incrementAndGet() % CLEANUP_INTERVAL == 0L) {
            lastUse.entries.removeIf { now - it.value >= cooldownNanos }
        }
        return if (remainingNanos == 0L) 0 else (remainingNanos + NANOS_PER_MILLISECOND - 1) / NANOS_PER_MILLISECOND
    }

    private companion object {
        const val CLEANUP_INTERVAL = 1_024L
        const val NANOS_PER_MILLISECOND = 1_000_000L
    }
}
