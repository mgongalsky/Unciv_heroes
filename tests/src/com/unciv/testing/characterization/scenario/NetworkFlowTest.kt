package com.unciv.testing.characterization.scenario

import com.sun.net.httpserver.HttpServer
import com.unciv.logic.GameStarter
import com.unciv.logic.multiplayer.storage.MultiplayerFileNotFoundException
import com.unciv.logic.multiplayer.storage.OnlineMultiplayerFiles
import com.unciv.models.simulation.SimulationSetup
import com.unciv.testing.city.CityTestFixture
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.Closeable
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

/** Фиксирует поведение файлового мультиплеера через настоящий HTTP и сериализацию игры. */
class NetworkFlowTest {
    /** Хранилище живёт один тест и принимает запросы только через петлевой интерфейс. */
    private class LocalStorage : Closeable {
        val data = ConcurrentHashMap<String, ByteArray>()
        val requests = CopyOnWriteArrayList<String>()
        @Volatile var rejectWrite: String? = null
        private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val url = "http://127.0.0.1:${server.address.port}"
        val client = OnlineMultiplayerFiles(url)

        init {
            server.createContext("/files/") { exchange ->
                try {
                    val name = exchange.requestURI.path.removePrefix("/files/")
                    val method = exchange.requestMethod
                    requests.add("$method $name")
                    val body = exchange.requestBody.use { it.readBytes() }
                    val status = when (method) {
                        "PUT" -> if (name == rejectWrite) 503 else {
                            data[name] = body
                            200
                        }
                        "GET" -> if (data.containsKey(name)) 200 else 404
                        else -> 405
                    }
                    val response = if (method == "GET" && status == 200) data.getValue(name)
                        else "status $status".toByteArray()
                    exchange.sendResponseHeaders(status, response.size.toLong())
                    exchange.responseBody.use { it.write(response) }
                } finally {
                    exchange.close()
                }
            }
            server.start()
        }

        override fun close() = server.stop(0)
    }

    /** Новый клиент восстанавливает мир целиком, включая юнита вне видимости другой стороны. */
    @Test(timeout = 120000)
    fun reconnectReadsPreviewAndFullWorldInSeparateRequests() {
        CityTestFixture().use {
            LocalStorage().use { storage ->
                val game = GameStarter.startNewGame(SimulationSetup.twoAi()) { }
                val id = game.gameId
                val china = game.getCivilization("China")
                val hidden = game.getCivilization("Greece").getCivUnits().first { it.currentTile !in china.viewableTiles }
                val position = hidden.currentTile.position.cpy()
                game.decisionRandom.nextInt(10)
                runBlocking {
                    storage.client.tryUploadGame(game, withPreview = true)
                    assertEquals(listOf("PUT $id", "PUT ${id}_Preview"), storage.requests.toList())
                    val reconnect = OnlineMultiplayerFiles(storage.url)
                    val preview = reconnect.tryDownloadGamePreview(id)
                    assertEquals(id, preview.gameId)
                    assertEquals(game.turns, preview.turns)
                    assertEquals(game.currentPlayer, preview.currentPlayer)
                    assertEquals(game.civilizations.map { it.civName }, preview.civilizations.map { it.civName })
                    val restored = reconnect.tryDownloadGame(id)
                    assertNotSame(game, restored)
                    assertEquals(id, restored.gameId)
                    assertEquals(game.decisionRandom.position, restored.decisionRandom.position)
                    val unit = restored.getCivilization("Greece").getCivUnits().first { it.id == hidden.id }
                    assertEquals(position, unit.currentTile.position)
                    assertFalse(unit.currentTile in restored.getCivilization("China").viewableTiles)
                    assertEquals(listOf("GET ${id}_Preview", "GET $id"), storage.requests.takeLast(2))
                }
            }
        }
    }

    /** Отказ первой записи исключает отправку превью, отказ второй оставляет прежнее превью рядом с новой игрой. */
    @Test(timeout = 120000)
    fun uploadFailuresExposeTheBoundaryBetweenGameAndPreview() {
        CityTestFixture().use {
            LocalStorage().use { storage ->
                val game = GameStarter.startNewGame(SimulationSetup.twoAi()) { }
                val id = game.gameId
                val client = storage.client
                runBlocking {
                    storage.rejectWrite = id
                    assertTrue(runCatching { client.tryUploadGame(game, true) }.exceptionOrNull() is Exception)
                    assertEquals(listOf("PUT $id"), storage.requests.toList())
                    assertTrue(storage.data.isEmpty())
                    storage.rejectWrite = null
                    client.tryUploadGame(game, true)
                    val previousTurn = game.turns
                    game.turns++
                    storage.rejectWrite = "${id}_Preview"
                    assertTrue(runCatching { client.tryUploadGame(game, true) }.exceptionOrNull() is Exception)
                    assertEquals(previousTurn, client.tryDownloadGamePreview(id).turns)
                    assertEquals(previousTurn + 1, client.tryDownloadGame(id).turns)
                }
            }
        }
    }

    /** Сервер сообщает об отсутствии файла отдельно от ошибки чтения повреждённых данных. */
    @Test(timeout = 60000)
    fun missingAndCorruptFilesHaveDifferentFailures() {
        CityTestFixture().use {
            LocalStorage().use { storage ->
                runBlocking {
                    val client = storage.client
                    assertTrue(runCatching { client.tryDownloadGame("absent") }.exceptionOrNull() is MultiplayerFileNotFoundException)
                    assertTrue(runCatching { client.tryDownloadGamePreview("absent") }.exceptionOrNull() is MultiplayerFileNotFoundException)
                    storage.data["broken"] = "{".toByteArray()
                    storage.data["broken_Preview"] = "{".toByteArray()
                    val failures = listOf(
                        runCatching { client.tryDownloadGame("broken") }.exceptionOrNull(),
                        runCatching { client.tryDownloadGamePreview("broken") }.exceptionOrNull()
                    )
                    for (failure in failures) {
                        assertTrue(failure is Exception)
                        assertFalse(failure is MultiplayerFileNotFoundException)
                    }
                }
            }
        }
    }

    /** Повторный вход наблюдателя сохраняет его цивилизацию и не передаёт ему текущий ход. */
    @Test
    fun spectatorIsReusedByPlayerIdWithoutTakingTheTurn() {
        CityTestFixture().use { fixture ->
            val game = fixture.game
            val active = game.currentPlayerCiv
            val count = game.civilizations.size
            val first = game.getSpectator("watcher-a")
            assertTrue(first.isSpectator())
            assertSame(first, game.getSpectator("watcher-a"))
            assertEquals(count + 1, game.civilizations.size)
            assertNotSame(first, game.getSpectator("watcher-b"))
            assertEquals(count + 2, game.civilizations.size)
            assertSame(active, game.currentPlayerCiv)
            assertEquals(active.civName, game.currentPlayer)
        }
    }

    /** Файловый клиент считает старую копию актуальной при изменении казны без передачи хода. */
    @Test
    fun sameTurnChangesAreInvisibleToLegacyFreshnessCheck() {
        CityTestFixture().use { fixture ->
            val previousApp = com.badlogic.gdx.Gdx.app
            val application = com.badlogic.gdx.Application::class.java
            var pollingStopped = false
            try {
                com.unciv.UncivGame.Current.files = com.unciv.logic.UncivFiles(
                    com.badlogic.gdx.backends.headless.HeadlessFiles()
                )
                // Клиент запускает опрос в конструкторе. Сразу завершаем его штатным обработчиком приложения.
                com.badlogic.gdx.Gdx.app = java.lang.reflect.Proxy.newProxyInstance(
                    application.classLoader, arrayOf(application)
                ) { _, method, args ->
                    if (method.name == "addLifecycleListener") {
                        (args!![0] as com.badlogic.gdx.LifecycleListener).dispose()
                        pollingStopped = true
                    }
                    null
                } as com.badlogic.gdx.Application
                val client = com.unciv.logic.multiplayer.OnlineMultiplayer()
                assertTrue(pollingStopped)
                val game = fixture.game
                val preview = game.asPreview()
                val previousGold = fixture.civilization.gold
                fixture.civilization.addGold(17)
                assertEquals(previousGold + 17, fixture.civilization.gold)
                assertTrue(client.hasLatestGameState(game, preview))
                preview.turns++
                assertFalse(client.hasLatestGameState(game, preview))
                preview.turns = game.turns
                preview.currentPlayer = "Greece"
                assertFalse(client.hasLatestGameState(game, preview))
            } finally {
                com.badlogic.gdx.Gdx.app = previousApp
            }
        }
    }

    /** Сетевой выбор стороны использует идентификатор из настроек и создаёт наблюдателя для незнакомого пользователя. */
    @Test
    fun onlineViewerFallsBackToSpectatorWhenPlayerIdIsUnknown() {
        CityTestFixture().use { fixture ->
            val game = fixture.game
            val userId = com.unciv.UncivGame.Current.settings.multiplayer.userId
            game.gameParameters.isOnlineMultiplayer = true
            fixture.civilization.playerId = userId
            assertSame(fixture.civilization, game.getPlayerToViewAs())
            fixture.civilization.playerId = "other-$userId"
            val viewer = game.getPlayerToViewAs()
            assertTrue(viewer.isSpectator())
            assertEquals(userId, viewer.playerId)
            assertSame(viewer, game.getPlayerToViewAs())
            assertSame(fixture.civilization, game.currentPlayerCiv)
        }
    }
}
