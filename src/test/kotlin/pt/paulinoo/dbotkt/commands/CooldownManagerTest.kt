package pt.paulinoo.dbotkt.commands

import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CooldownManagerTest {
    @Test
    fun zeroCooldownAlwaysAllows() {
        val manager = CooldownManager(0)
        assertEquals(0, manager.check("user", "skip"))
        assertEquals(0, manager.check("user", "skip"))
    }

    @Test
    fun blocksWithinWindow() {
        val manager = CooldownManager(10_000)
        assertEquals(0, manager.check("user", "skip"), "first use is allowed")
        assertTrue(manager.check("user", "skip") > 0, "second use within the window is blocked")
    }

    @Test
    fun cooldownIsPerUserAndPerCommand() {
        val manager = CooldownManager(10_000)
        assertEquals(0, manager.check("user", "skip"))
        assertEquals(0, manager.check("user", "stop"), "different command is independent")
        assertEquals(0, manager.check("other", "skip"), "different user is independent")
    }

    @Test
    fun concurrentChecksAllowOnlyOneUse() {
        val manager = CooldownManager(10_000)
        val start = CountDownLatch(1)
        val executor = Executors.newFixedThreadPool(8)
        val results = java.util.concurrent.ConcurrentLinkedQueue<Long>()
        repeat(32) {
            executor.submit {
                start.await()
                results.add(manager.check("user", "skip"))
            }
        }

        start.countDown()
        executor.shutdown()
        assertTrue(executor.awaitTermination(5, java.util.concurrent.TimeUnit.SECONDS))
        assertEquals(1, results.count { it == 0L })
    }
}
