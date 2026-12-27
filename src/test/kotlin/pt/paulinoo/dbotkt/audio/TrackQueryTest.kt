package pt.paulinoo.dbotkt.audio

import kotlin.test.Test
import kotlin.test.assertEquals

class TrackQueryTest {
    @Test
    fun wordsAreSearched() {
        assertEquals(TrackQuery("ytsearch:bohemian rhapsody", isSearch = true), TrackQuery.parse(" bohemian rhapsody "))
    }

    @Test
    fun linksAreLoadedAsTheyAre() {
        val links =
            listOf(
                "https://open.spotify.com/track/abc",
                "https://open.spotify.com/album/abc",
                "https://www.youtube.com/shorts/dQw4w9WgXcQ",
                "https://youtu.be/dQw4w9WgXcQ?si=x",
            )
        links.forEach { assertEquals(TrackQuery(it, isSearch = false), TrackQuery.parse(it)) }
    }

    @Test
    fun findsALinkInsideTextAndDiscordsAngleBrackets() {
        assertEquals("https://youtu.be/abc", TrackQuery.parse("listen <https://youtu.be/abc> please").identifier)
    }

    @Test
    fun localPathsNeverReachTheLoader() {
        assertEquals("ytsearch:/etc/open.spotify.com/playlist", TrackQuery.parse("/etc/open.spotify.com/playlist").identifier)
    }
}
