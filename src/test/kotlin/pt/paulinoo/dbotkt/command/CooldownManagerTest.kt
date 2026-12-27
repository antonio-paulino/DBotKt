package pt.paulinoo.dbotkt.command

import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

class CooldownManagerTest {
    @Test
    fun zeroCooldownAlwaysAllows() {
        val manager = CooldownManager(Duration.ZERO)
        repeat(2) { assertEquals(Duration.ZERO, manager.tryAcquire(1, "skip")) }
    }

    @Test
    fun blocksUntilTheCooldownPasses() {
        val manager = CooldownManager(50.milliseconds)
        assertEquals(Duration.ZERO, manager.tryAcquire(1, "skip"))
        assertTrue(manager.tryAcquire(1, "skip").isPositive())
        Thread.sleep(80)
        assertEquals(Duration.ZERO, manager.tryAcquire(1, "skip"))
    }

    @Test
    fun cooldownIsPerUserAndPerCommand() {
        val manager = CooldownManager(10.seconds)
        assertEquals(Duration.ZERO, manager.tryAcquire(1, "skip"))
        assertEquals(Duration.ZERO, manager.tryAcquire(1, "stop"))
        assertEquals(Duration.ZERO, manager.tryAcquire(2, "skip"))
    }

    @Test
    fun concurrentCallsAllowOnlyOneUse() {
        val manager = CooldownManager(10.seconds)
        val start = CountDownLatch(1)
        val executor = Executors.newFixedThreadPool(8)
        val results = ConcurrentLinkedQueue<Duration>()
        repeat(32) {
            executor.submit {
                start.await()
                results.add(manager.tryAcquire(1, "skip"))
            }
        }
        start.countDown()
        executor.shutdown()
        assertTrue(executor.awaitTermination(5, TimeUnit.SECONDS))
        assertEquals(1, results.count { it == Duration.ZERO })
    }
}
