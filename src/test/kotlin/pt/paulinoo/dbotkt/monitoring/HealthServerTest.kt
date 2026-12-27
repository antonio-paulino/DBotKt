package pt.paulinoo.dbotkt.monitoring

import java.net.HttpURLConnection
import java.net.URI
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HealthServerTest {
    private fun request(
        port: Int,
        method: String = "GET",
    ): Pair<Int, String> {
        val connection = URI("http://localhost:$port/health").toURL().openConnection() as HttpURLConnection
        connection.requestMethod = method
        return try {
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            code to (stream?.bufferedReader()?.use { it.readText() } ?: "")
        } finally {
            connection.disconnect()
        }
    }

    @Test
    fun serves200WithJsonWhenHealthy() {
        val server = HealthServer(0) { HealthStatus(true, "TEST") }
        server.start()
        try {
            val (code, body) = request(server.boundPort)
            assertEquals(200, code)
            assertTrue(body.contains("\"healthy\":true"))
        } finally {
            server.close()
        }
    }

    @Test
    fun serves503WhenUnhealthy() {
        val server = HealthServer(0) { HealthStatus(false, "TEST") }
        server.start()
        try {
            val (code, _) = request(server.boundPort)
            assertEquals(503, code)
        } finally {
            server.close()
        }
    }

    @Test
    fun rejectsUnsupportedMethods() {
        val server = HealthServer(0) { HealthStatus(true, "TEST") }
        server.start()
        try {
            val (code, _) = request(server.boundPort, "POST")
            assertEquals(405, code)
        } finally {
            server.close()
        }
    }
}
