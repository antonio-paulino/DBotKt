package pt.paulinoo.dbotkt.audio

import com.sedmelluq.discord.lavaplayer.tools.io.HttpClientTools
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.net.URI
import java.time.Duration
import java.util.concurrent.ConcurrentHashMap
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LiveSegmentsTest {
    private val pages = ConcurrentHashMap<String, String>()
    private val server =
        HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/") { exchange ->
                val body = pages[exchange.requestURI.path]?.toByteArray()
                exchange.sendResponseHeaders(if (body == null) 403 else 200, body?.size?.toLong() ?: -1)
                body?.let(exchange.responseBody::write)
                exchange.close()
            }
            start()
        }
    private val http = HttpClientTools.createCookielessThreadLocalManager()

    @AfterTest
    fun close() {
        http.close()
        server.stop(0)
    }

    @Test
    fun startsNearTheLiveEndAndFollowsThePlaylist() {
        publish("/list", "/a", 1..10)
        val segments = segments("/list")

        assertTrue(segments.refresh())
        assertEquals(listOf("8", "9", "10"), List(3) { segments.read() })

        publish("/list", "/a", 2..11, ended = true)
        assertEquals("11", segments.read())
        assertNull(segments.next())
    }

    @Test
    fun continuesWithoutRepeatingWhenTheLinksExpire() {
        publish("/old", "/a", 1..5)
        val segments = segments("/old", renewed = "/new")
        segments.refresh()
        repeat(3) { segments.read() }

        pages.remove("/old")
        publish("/new", "/b", 1..6)

        assertEquals("6", segments.read())
    }

    @Test
    fun skipsToWhatIsLiveWhenAPieceIsGone() {
        publish("/list", "/a", 1..5)
        val segments = segments("/list")
        segments.refresh()
        pages.keys.removeIf { it.startsWith("/a/") }
        publish("/list", "/a", 6..9)

        assertEquals("7", segments.read())
    }

    @Test
    fun endsWhenNothingNewIsPublished() {
        publish("/list", "/a", 1..1)
        val segments = segments("/list")
        segments.refresh()
        segments.read()

        assertNull(segments.next())
    }

    @Test
    fun reportsAnUnusablePlaylist() = assertFalse(segments("/missing").refresh())

    private fun segments(
        path: String,
        renewed: String? = null,
    ) = LiveSegments(http.`interface`, address(path), Duration.ofMillis(5), Duration.ofMillis(200)) { renewed?.let(::address) }

    private fun LiveSegments.read(): String? = next()?.use { it.readBytes().decodeToString() }

    private fun address(path: String) = URI("http://127.0.0.1:${server.address.port}$path")

    private fun publish(
        list: String,
        folder: String,
        numbers: IntRange,
        ended: Boolean = false,
    ) {
        numbers.forEach { pages["$folder/sq/$it/x"] = "$it" }
        val entries = numbers.joinToString("\n") { "#EXTINF:5.0,\n$folder/sq/$it/x" }
        pages[list] = "#EXTM3U\n$entries" + if (ended) "\n#EXT-X-ENDLIST" else ""
    }
}
