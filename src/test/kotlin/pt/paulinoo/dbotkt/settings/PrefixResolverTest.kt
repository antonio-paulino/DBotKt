package pt.paulinoo.dbotkt.settings

import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PrefixResolverTest {
    private val directory = Files.createTempDirectory("prefixes")
    private val settings = GuildSettingsStore(directory.resolve("settings.json"))
    private val resolver = PrefixResolver(settings, listOf("!", "!!", "."))

    @AfterTest
    fun cleanUp() {
        directory.toFile().deleteRecursively()
    }

    @Test
    fun globalPrefixesMatchLongestFirst() {
        assertEquals("play x", resolver.stripPrefix(1, "!play x"))
        assertEquals("play x", resolver.stripPrefix(1, "!!play x"))
        assertNull(resolver.stripPrefix(1, "play x"))
        assertEquals("!", resolver.primary(null))
    }

    @Test
    fun aServerPrefixReplacesTheGlobalOnes() {
        settings.update(1) { it.copy(prefix = "?") }
        assertEquals("play", resolver.stripPrefix(1, "?play"))
        assertNull(resolver.stripPrefix(1, "!play"))
        assertEquals("play", resolver.stripPrefix(2, "!play"))
        assertEquals("?", resolver.primary(1))
    }
}
