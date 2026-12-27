package pt.paulinoo.dbotkt.audio

import com.sedmelluq.discord.lavaplayer.tools.JsonBrowser
import com.sedmelluq.discord.lavaplayer.tools.Units
import com.sedmelluq.discord.lavaplayer.track.AudioPlaylist
import com.sedmelluq.discord.lavaplayer.track.AudioReference
import com.sedmelluq.discord.lavaplayer.track.BasicAudioPlaylist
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

    @Test
    fun recognisesLiveStreamsInSearchResults() {
        val live = source.parseVideo(JsonBrowser.parse("""{"id":"abc","title":"Radio","uploader":"A","live_status":"is_live"}"""))
        val video = source.parseVideo(JsonBrowser.parse("""{"id":"abc","title":"Song","uploader":"A","live_status":null}"""))

        assertTrue(live.info.isStream)
        assertFalse(video.info.isStream)
    }

    @Test
    fun startsAPlaylistWithTheLinkedVideo() {
        val tracks =
            listOf("aaaaaaaaaaa", "bbbbbbbbbbb").map {
                source.parseVideo(JsonBrowser.parse("""{"id":"$it","title":"$it","uploader":"A"}"""))
            }
        val playlist = BasicAudioPlaylist("List", tracks, null, false)

        fun selected(link: String) = (source.selectLinkedVideo(playlist, link) as AudioPlaylist).selectedTrack?.identifier

        assertEquals("bbbbbbbbbbb", selected("https://www.youtube.com/watch?v=bbbbbbbbbbb&list=PL1"))
        assertEquals("bbbbbbbbbbb", selected("https://youtu.be/bbbbbbbbbbb?list=PL1"))
        assertNull(selected("https://www.youtube.com/playlist?list=PL1"))
        assertNull(selected("https://www.youtube.com/watch?v=ccccccccccc&list=PL1"))
    }

    @Test
    fun ignoresNoticesBeforeTheAnswer() {
        val stream = YtdlpClient.parse("Deprecated Feature: old Python\n{\"url\":\"https://example.com/audio\",\"ext\":\"webm\"}\n")

        assertEquals("https://example.com/audio", stream.url.toString())
    }
}
