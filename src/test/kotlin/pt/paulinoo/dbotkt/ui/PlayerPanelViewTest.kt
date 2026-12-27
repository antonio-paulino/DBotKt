package pt.paulinoo.dbotkt.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PlayerPanelViewTest {
    @Test
    fun youTubeLinksUseTheThumbnailThatAlwaysExists() {
        val links =
            listOf(
                "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
                "https://www.youtube.com/watch?list=RD&v=dQw4w9WgXcQ&index=2",
                "https://music.youtube.com/watch?v=dQw4w9WgXcQ",
                "https://youtu.be/dQw4w9WgXcQ",
                "https://www.youtube.com/shorts/dQw4w9WgXcQ",
            )
        for (link in links) {
            assertEquals(
                "https://img.youtube.com/vi/dQw4w9WgXcQ/hqdefault.jpg",
                PlayerPanelView.thumbnail(link, "https://i.ytimg.com/vi/dQw4w9WgXcQ/maxresdefault.jpg"),
                link,
            )
        }
    }

    @Test
    fun otherSourcesUseTheirOwnArtwork() {
        val artwork = "https://i.scdn.co/image/ab67616d0000b273abcdef"
        assertEquals(artwork, PlayerPanelView.thumbnail("https://open.spotify.com/track/xyz", artwork))
        assertNull(PlayerPanelView.thumbnail("https://example.com/audio.mp3", null))
        assertNull(PlayerPanelView.thumbnail(null, ""))
    }
}
