package pt.paulinoo.dbotkt.monitoring

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import org.slf4j.LoggerFactory
import java.net.InetSocketAddress

data class HealthStatus(val healthy: Boolean, val status: String)

/**
 * Minimal HTTP server, built on the JDK's own [HttpServer], for uptime monitors and container
 * health checks. `GET /health` answers 200 when [currentStatus] is healthy and 503 otherwise.
 */
class HealthServer(
    private val port: Int,
    private val currentStatus: () -> HealthStatus,
) : AutoCloseable {
    private val logger = LoggerFactory.getLogger(HealthServer::class.java)
    private var server: HttpServer? = null

    /** The port actually bound, which differs from the requested one when that was 0. */
    val boundPort: Int
        get() = server?.address?.port ?: -1

    fun start() {
        server =
            HttpServer.create(InetSocketAddress(port), 0).apply {
                createContext("/health", ::handle)
                start()
            }
        logger.info("Health endpoint listening on :{}/health", boundPort)
    }

    override fun close() {
        server?.stop(0)
        server = null
    }

    private fun handle(exchange: HttpExchange) {
        try {
            respond(exchange)
        } catch (e: Exception) {
            logger.warn("Health request failed", e)
        } finally {
            exchange.close()
        }
    }

    private fun respond(exchange: HttpExchange) {
        if (exchange.requestMethod != "GET" && exchange.requestMethod != "HEAD") {
            exchange.responseHeaders.add("Allow", "GET, HEAD")
            exchange.sendResponseHeaders(405, -1)
            return
        }

        val current = currentStatus()
        val body = """{"healthy":${current.healthy},"status":"${current.status}"}""".toByteArray()
        val code = if (current.healthy) 200 else 503
        exchange.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
        if (exchange.requestMethod == "HEAD") {
            exchange.sendResponseHeaders(code, -1)
        } else {
            exchange.sendResponseHeaders(code, body.size.toLong())
            exchange.responseBody.write(body)
        }
    }
}
