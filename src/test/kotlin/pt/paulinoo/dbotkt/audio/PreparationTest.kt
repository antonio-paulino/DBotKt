package pt.paulinoo.dbotkt.audio

import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class PreparationTest {
    @Test
    fun doesTheWorkWhenNothingStartedIt() {
        assertEquals("ready", Preparation { "ready" }.await())
    }

    @Test
    fun waitsForWorkAlreadyRunningInsteadOfRepeatingIt() {
        val runs = AtomicInteger()
        val started = CountDownLatch(1)
        val mayFinish = CountDownLatch(1)
        val preparation =
            Preparation {
                started.countDown()
                mayFinish.await()
                runs.incrementAndGet()
            }
        thread { preparation.start() }
        started.await()
        thread { mayFinish.countDown() }

        assertEquals(1, preparation.await())
        assertEquals(1, preparation.await())
        assertEquals(1, runs.get())
    }

    @Test
    fun reportsAFailureOnlyWhenTheResultIsNeeded() {
        val preparation = Preparation<String> { throw IOException("no network") }
        preparation.start()

        assertFailsWith<IOException> { preparation.await() }
    }

    @Test
    fun maintenanceSurvivesAMissingProgram() {
        YtdlpMaintenance("no-such-yt-dlp-program", autoUpdate = true).run()
    }
}
