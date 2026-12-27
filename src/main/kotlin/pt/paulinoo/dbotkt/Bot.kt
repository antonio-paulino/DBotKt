package pt.paulinoo.dbotkt

import org.slf4j.LoggerFactory
import pt.paulinoo.dbotkt.app.BotApplication
import pt.paulinoo.dbotkt.config.BotConfig
import pt.paulinoo.dbotkt.config.ConfigurationException
import java.util.TimeZone
import kotlin.system.exitProcess

fun main() {
    // Must run before the first log line: slf4j-simple formats timestamps with the default zone.
    System.getenv("TZ")?.takeIf { it.isNotBlank() }?.let { TimeZone.setDefault(TimeZone.getTimeZone(it)) }
    val logger = LoggerFactory.getLogger("pt.paulinoo.dbotkt.Bot")

    val application =
        try {
            BotApplication(BotConfig.fromEnvironment(System.getenv()))
        } catch (e: ConfigurationException) {
            logger.error(e.message)
            exitProcess(1)
        }
    Runtime.getRuntime().addShutdownHook(Thread(application::close, "shutdown"))

    try {
        application.start()
    } catch (e: Exception) {
        logger.error("The bot could not start", e)
        exitProcess(1)
    }
}
