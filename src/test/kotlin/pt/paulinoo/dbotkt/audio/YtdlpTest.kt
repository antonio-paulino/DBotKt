package pt.paulinoo.dbotkt.audio

import com.sedmelluq.discord.lavaplayer.tools.JsonBrowser
import com.sedmelluq.discord.lavaplayer.tools.Units
import com.sedmelluq.discord.lavaplayer.track.AudioReference
import pt.paulinoo.dbotkt.monitoring.BotMetrics
import pt.paulinoo.dbotkt.testing.FakePlayerManager
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class YtdlpTest {
    private val source = YtdlpSource("no-such-yt-dlp-program", BotMetrics()) { null }

    @Test
    fun readsTheLinkAndWhenItStartsWorking() {
        val stream =
            YtdlpClient.parse(
                """{"url":"https://example.com/audio?a=1","ext":"webm","filesize":3468211,"available_at":1798340183}""",
            )

        assertEquals("https://example.com/audio?a=1", stream.url.toString())
        assertTrue(stream.isWebm)
        assertEquals(3468211, stream.contentLength)
        assertEquals(Instant.ofEpochSecond(1798340183), stream.availableAt)
    }

    @Test
    fun acceptsMissingSizeAndAvailability() {
        val stream = YtdlpClient.parse("""{"url":"https://example.com/audio","ext":"m4a","filesize":null}""")

        assertFalse(stream.isWebm)
        assertEquals(Units.CONTENT_LENGTH_UNKNOWN, stream.contentLength)
        assertNull(stream.availableAt)
    }

    @Test
    fun reportsAnAnswerWithoutLink() {
        assertFailsWith<IOException> { YtdlpClient.parse("""{"title":"no formats"}""") }
    }

    @Test
    fun acceptsARecentSetup() {
        val setup =
            YtdlpSetup.parse(
                """
                [debug] yt-dlp version stable@2026.12.12 from yt-dlp/yt-dlp [0a046790f] (zip)
                [debug] JS runtimes: deno-2.9.10
                """.trimIndent(),
            )

        assertEquals(YtdlpSetup("2026.12.12", "deno-2.9.10"), setup)
        assertEquals(emptyList(), setup?.problems(LocalDate.of(2026, 12, 27)))
    }

    @Test
    fun warnsAboutAnOldVersionAndAMissingRuntime() {
        val setup = YtdlpSetup.parse("[debug] yt-dlp version stable@2026.06.09 from x\r\n[debug] JS runtimes: none\r\n")

        assertEquals(YtdlpSetup("2026.06.09", null), setup)
        assertEquals(2, setup?.problems(LocalDate.of(2026, 12, 27))?.size)
    }

    @Test
    fun ignoresAnUnreadableVersionDate() {
        assertEquals(emptyList(), YtdlpSetup("2026.99.99", "deno").problems(LocalDate.of(2026, 12, 27)))
        assertNull(YtdlpSetup.parse("something else"))
    }

    @Test
    fun leavesTheLookupToTheNextSourceWhenYtdlpFails() {
        assertNull(source.loadItem(FakePlayerManager(), AudioReference("ytsearch:anything", null)))
    }

    @Test
    fun keepsTheFallbackWhenATrackIsRepeated() {
        val track = source.parseVideo(JsonBrowser.parse("""{"id":"abc","title":"Song","uploader":"Artist","url":"https://youtu.be/abc"}"""))

        assertIs<YtdlpTrack>(track)
        assertIs<YtdlpTrack>(track.makeClone())
    }
}
