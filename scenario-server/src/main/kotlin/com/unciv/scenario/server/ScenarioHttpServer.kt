package com.unciv.scenario.server

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import com.unciv.logic.multiplayer.ScenarioGameSession
import com.unciv.scenario.protocol.ScenarioCodec
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.net.InetSocketAddress
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/** Одна партия на адрес. Только владелец сервера назначает токены людям и наблюдателям. */
class ScenarioHttpServer(
    address: InetSocketAddress,
    private val room: ScenarioGameSession,
    access: Map<String, String?>
) : Closeable {
    companion object {
        private val random = SecureRandom()
        /** Выдаётся вне игрового протокола и не включается в снимки или URL. */
        fun newToken(): String = Base64.getUrlEncoder().withoutPadding()
            .encodeToString(ByteArray(32).also { random.nextBytes(it) })
    }

    private val seats = access.toMap().also { map ->
        require(map.isNotEmpty() && map.keys.all { it.matches(Regex("[A-Za-z0-9_-]{43}")) })
        val players = map.values.filterNotNull()
        require(players.distinct().size == players.size)
        require(players.all { room.read(it).viewer == it })
    }
    private val workers = ThreadPoolExecutor(4, 4, 0L, TimeUnit.MILLISECONDS, ArrayBlockingQueue<Runnable>(64))
    private val server = HttpServer.create(address, 32).apply {
        executor = workers
        createContext("/") { exchange -> handle(exchange) }
    }
    val port: Int get() = server.address.port
    fun start() = server.start()
    override fun close() {
        server.stop(0)
        workers.shutdownNow()
    }

    /** Ограничение действует и при передаче тела частями без Content-Length. */
    private fun readCommand(exchange: HttpExchange): String? {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(1024)
        exchange.requestBody.use { input ->
            while (true) {
                val size = input.read(buffer)
                if (size < 0) break
                if (output.size() + size > ScenarioCodec.MAX_REQUEST_BYTES) return null
                output.write(buffer, 0, size)
            }
        }
        return Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(output.toByteArray())).toString()
    }

    private fun handle(exchange: HttpExchange) {
        fun respond(status: Int, body: String = "{}") {
            val bytes = body.toByteArray()
            exchange.responseHeaders.set("Content-Type", "application/json; charset=utf-8")
            exchange.responseHeaders.set("Cache-Control", "no-store")
            exchange.sendResponseHeaders(status, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        try {
            val auth = exchange.requestHeaders["Authorization"]?.singleOrNull()
            if (auth == null || !auth.startsWith("Bearer ")) return respond(401)
            val token = auth.removePrefix("Bearer ")
            if (!seats.containsKey(token)) return respond(401)
            val player = seats[token]
            if (exchange.requestURI.rawQuery != null) return respond(400)
            when (exchange.requestURI.rawPath) {
                "/v1/scenario/snapshot" -> {
                    if (exchange.requestMethod != "GET") return respond(405)
                    respond(200, ScenarioCodec.encode(room.read(player)))
                }
                "/v1/scenario/command" -> {
                    if (exchange.requestMethod != "POST") return respond(405)
                    val type = exchange.requestHeaders.getFirst("Content-Type")?.substringBefore(';')?.trim()
                    if (!type.equals("application/json", true)) return respond(415)
                    val request = try {
                        val body = readCommand(exchange) ?: return respond(413)
                        ScenarioCodec.request(body)
                    } catch (_: IllegalArgumentException) {
                        return respond(400)
                    } catch (_: CharacterCodingException) {
                        return respond(400)
                    }
                    // Потеря соединения при отправке не отменяет уже записанную квитанцию.
                    val reply = room.submit(player, request)
                    respond(200, ScenarioCodec.encode(reply))
                }
                else -> respond(404)
            }
        } finally {
            exchange.close()
        }
    }
}
