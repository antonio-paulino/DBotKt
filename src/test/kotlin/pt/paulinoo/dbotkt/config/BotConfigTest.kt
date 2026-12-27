package pt.paulinoo.dbotkt.config

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

class BotConfigTest {
    private val required = mapOf("DISCORD_TOKEN" to "token", "SPOTIFY_CLIENT_ID" to "id", "SPOTIFY_CLIENT_SECRET" to "secret")

    private fun parse(vararg extra: Pair<String, String>) = BotConfig.fromEnvironment(required + extra)

    @Test
    fun usesDefaultsForEverythingOptional() {
        val config = parse()
        assertEquals(listOf("!"), config.prefixes)
        assertEquals(emptySet(), config.adminIds)
        assertEquals(2.seconds, config.commandCooldown)
        assertEquals(8080, config.healthPort)
        assertEquals("US", config.spotify.market)
        assertNull(config.youtube.cipher)
    }

    @Test
    fun reportsEveryMissingVariableAtOnce() {
        val error = assertFailsWith<ConfigurationException> { BotConfig.fromEnvironment(mapOf("DISCORD_TOKEN" to " ")) }
        required.keys.forEach { assertContains(error.message!!, it) }
    }

    @Test
    fun parsesListsAndIgnoresInvalidAdminIds() {
        val config = parse("PREFIXES" to "!  .", "ADMIN_IDS" to "1, 2,oops,")
        assertEquals(listOf("!", "."), config.prefixes)
        assertEquals(setOf(1L, 2L), config.adminIds)
    }

    @Test
    fun healthEndpointCanBeDisabledOrRejected() {
        assertNull(parse("HEALTH_ENABLED" to "False").healthPort)
        assertNull(parse("HEALTH_PORT" to "off").healthPort)
        assertFailsWith<ConfigurationException> { parse("HEALTH_PORT" to "99999") }
    }

    @Test
    fun cipherNeedsBothUrlAndPassword() {
        assertNull(parse("YT_CIPHER" to "http://localhost").youtube.cipher)
        assertNotNull(parse("YT_CIPHER" to "http://localhost", "YT_CIPHER_PASSWORD" to "x").youtube.cipher)
    }

    @Test
    fun zeroOrInvalidCooldownsAreAccepted() {
        assertEquals(Duration.ZERO, parse("COMMAND_COOLDOWN_SECONDS" to "0").commandCooldown)
        assertEquals(2.seconds, parse("COMMAND_COOLDOWN_SECONDS" to "abc").commandCooldown)
    }
}
