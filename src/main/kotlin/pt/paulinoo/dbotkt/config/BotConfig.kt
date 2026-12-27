package pt.paulinoo.dbotkt.config

import org.slf4j.LoggerFactory
import java.nio.file.Path
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

class ConfigurationException(message: String) : RuntimeException(message)

// Plain classes rather than data classes: a generated toString() would print the secrets.
class SpotifyConfig(val clientId: String, val clientSecret: String, val market: String)

class CipherConfig(val url: String, val password: String)

class YoutubeConfig(val refreshToken: String?, val cipher: CipherConfig?, val ytdlpPath: String?, val ytdlpAutoUpdate: Boolean)

/** Every setting the bot reads from its environment, validated once at startup. */
class BotConfig(
    val discordToken: String,
    val spotify: SpotifyConfig,
    val youtube: YoutubeConfig,
    val prefixes: List<String>,
    val adminIds: Set<Long>,
    val commandCooldown: Duration,
    val guildSettingsFile: Path,
    /** Null when the health endpoint is disabled. */
    val healthPort: Int?,
) {
    companion object {
        private val logger = LoggerFactory.getLogger(BotConfig::class.java)

        const val DEFAULT_PREFIX = "!"
        private const val DEFAULT_HEALTH_PORT = 8080
        private const val DEFAULT_COOLDOWN_SECONDS = 2L

        /** Reads and validates the configuration, reporting every problem at once. */
        fun fromEnvironment(environment: Map<String, String>): BotConfig {
            val problems = mutableListOf<String>()

            fun optional(name: String): String? = environment[name]?.trim()?.takeIf { it.isNotEmpty() }

            fun required(name: String): String = optional(name) ?: "".also { problems += "$name is required but not set" }

            val cipherUrl = optional("YT_CIPHER")
            val cipherPassword = optional("YT_CIPHER_PASSWORD")
            val config =
                BotConfig(
                    discordToken = required("DISCORD_TOKEN"),
                    spotify =
                        SpotifyConfig(
                            clientId = required("SPOTIFY_CLIENT_ID"),
                            clientSecret = required("SPOTIFY_CLIENT_SECRET"),
                            market = optional("SPOTIFY_MARKET") ?: "US",
                        ),
                    youtube =
                        YoutubeConfig(
                            refreshToken = optional("YT_REFRESH_TOKEN"),
                            cipher =
                                if (cipherUrl != null && cipherPassword != null) {
                                    CipherConfig(cipherUrl, cipherPassword)
                                } else {
                                    null
                                },
                            ytdlpPath = optional("YTDLP_PATH"),
                            ytdlpAutoUpdate = optional("YTDLP_AUTO_UPDATE").equals("true", ignoreCase = true),
                        ),
                    prefixes = parsePrefixes(optional("PREFIXES")),
                    adminIds = parseAdminIds(optional("ADMIN_IDS")),
                    commandCooldown = parseCooldown(optional("COMMAND_COOLDOWN_SECONDS")),
                    guildSettingsFile = Path.of(optional("GUILD_SETTINGS_FILE") ?: "data/guild-settings.json"),
                    healthPort = parseHealthPort(optional("HEALTH_ENABLED"), optional("HEALTH_PORT"), problems),
                )

            if (problems.isNotEmpty()) {
                throw ConfigurationException("Invalid configuration:\n" + problems.joinToString("\n") { "  - $it" })
            }
            return config
        }

        private fun parsePrefixes(value: String?): List<String> =
            value?.split(Regex("\\s+"))?.filter { it.isNotEmpty() }?.takeIf { it.isNotEmpty() }
                ?: listOf(DEFAULT_PREFIX)

        private fun parseAdminIds(value: String?): Set<Long> =
            value.orEmpty()
                .split(",")
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .mapNotNull { id ->
                    id.toLongOrNull() ?: null.also { logger.warn("Ignoring an ADMIN_IDS entry that is not a Discord user ID") }
                }
                .toSet()

        private fun parseCooldown(value: String?): Duration {
            if (value == null) return DEFAULT_COOLDOWN_SECONDS.seconds
            val seconds = value.toLongOrNull()
            if (seconds == null) {
                logger.warn("COMMAND_COOLDOWN_SECONDS is not a number; using {}s", DEFAULT_COOLDOWN_SECONDS)
                return DEFAULT_COOLDOWN_SECONDS.seconds
            }
            return seconds.coerceAtLeast(0).seconds
        }

        private fun parseHealthPort(
            enabled: String?,
            port: String?,
            problems: MutableList<String>,
        ): Int? {
            if (enabled.equals("false", ignoreCase = true) || port.equals("off", ignoreCase = true)) return null
            if (port == null) return DEFAULT_HEALTH_PORT
            val parsed = port.toIntOrNull()?.takeIf { it in 1..65_535 }
            if (parsed == null) problems += "HEALTH_PORT must be a number between 1 and 65535, or 'off'"
            return parsed
        }
    }
}
