package pt.paulinoo.dbotkt.app

import pt.paulinoo.dbotkt.config.BotConfig
import java.nio.file.Files
import kotlin.test.Test

class BotApplicationTest {
    /** Builds the real object graph, without connecting, to catch wiring and initialisation mistakes. */
    @Test
    fun everyPartCanBeCreatedAndClosed() {
        val directory = Files.createTempDirectory("application")
        val environment =
            mapOf(
                "DISCORD_TOKEN" to "test",
                "SPOTIFY_CLIENT_ID" to "test",
                "SPOTIFY_CLIENT_SECRET" to "test",
                "YTDLP_PATH" to "yt-dlp",
                "GUILD_SETTINGS_FILE" to directory.resolve("settings.json").toString(),
            )
        BotApplication(BotConfig.fromEnvironment(environment)).close()
        directory.toFile().deleteRecursively()
    }
}
