package pt.paulinoo.dbotkt.lyrics

import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assumptions.assumeTrue
import java.io.IOException
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LrcLibClientTest {
    private val client = LrcLibClient()

    @AfterTest
    fun tearDown() = client.close()

    @Test
    fun picksTheClosestDuration() {
        val results = listOf(lyrics(1, 355.0), lyrics(2, 237.0), lyrics(3, 100.0))
        assertEquals(2, LrcLibClient.pickBest(results, durationMs = 240_000)?.id)
    }

    @Test
    fun prefersSyncedLyricsOnADurationTie() {
        val results = listOf(lyrics(1, 200.0, synced = null), lyrics(2, 200.0))
        assertEquals(2, LrcLibClient.pickBest(results, durationMs = 200_000)?.id)
        assertEquals(2, LrcLibClient.pickBest(results, durationMs = null)?.id)
    }

    @Test
    fun ignoresInstrumentalsWhenThereAreLyrics() {
        val results = listOf(lyrics(1, 200.0, instrumental = true, plain = null, synced = null), lyrics(2, 205.0))
        assertEquals(2, LrcLibClient.pickBest(results, durationMs = 200_000)?.id)
        assertNull(LrcLibClient.pickBest(emptyList(), durationMs = 1_000))
    }

    @Test
    fun cleansYouTubeNamingFromTitlesAndArtists() {
        assertEquals("Queen", LrcLibClient.cleanArtist("Queen - Topic"))
        assertEquals("Eminem", LrcLibClient.cleanArtist("EminemVEVO"))
        assertEquals("Coldplay", LrcLibClient.cleanArtist("Coldplay - Official Artist Channel"))
        assertEquals("Tame Impala", LrcLibClient.cleanArtist("Tame Impala"))
        assertEquals("Song", LrcLibClient.cleanTitle("Song (Official Video) [HD]"))
    }

    // ---- Integration tests against the live LRCLIB API ----

    @Test
    fun searchFindsSeveralVersionsAndLoadsOneById() =
        withNetwork {
            val results = client.search("bohemian rhapsody")
            assertTrue(results.size > 1, "a partial search should give several versions to choose from")
            assertTrue(results.any { it.artistName.contains("Queen", ignoreCase = true) })

            val best = assertNotNull(LrcLibClient.pickBest(results, durationMs = 355_000))
            assertContains(assertNotNull(client.getById(best.id)).plainLyrics.orEmpty(), "fantasy", ignoreCase = true)
        }

    @Test
    fun searchReturnsNothingForAnUnknownSong() =
        withNetwork {
            assertTrue(client.search("zzzqwxyz not a real song 1234567890").isEmpty())
        }

    /** Skips the test, instead of failing it, when LRCLIB cannot be reached. */
    private fun withNetwork(block: suspend () -> Unit) =
        runBlocking {
            var lastError: IOException? = null
            repeat(2) {
                try {
                    return@runBlocking block()
                } catch (e: IOException) {
                    lastError = e
                }
            }
            assumeTrue(false, "LRCLIB is not reachable: ${lastError?.message}")
        }

    private fun lyrics(
        id: Long,
        durationSeconds: Double,
        instrumental: Boolean = false,
        plain: String? = "plain lyrics",
        synced: String? = "[00:00.00] synced",
    ) = Lyrics(id, "Track $id", "Artist", null, durationSeconds, instrumental, plain, synced)
}
