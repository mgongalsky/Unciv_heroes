package com.unciv.testing.characterization.scenario

import com.unciv.infrastructure.battle.network.BattleHttpException
import com.unciv.infrastructure.battle.network.BattleHttpTransport
import com.unciv.infrastructure.battle.network.UrlBattleHttpTransport
import com.unciv.infrastructure.scenario.RemoteScenarioClient
import com.unciv.logic.GameStarter
import com.unciv.logic.civilization.PlayerType
import com.unciv.logic.multiplayer.ScenarioGameSession
import com.unciv.models.metadata.Player
import com.unciv.models.simulation.SimulationSetup
import com.unciv.pure.application.scenario.TurnPhase
import com.unciv.scenario.protocol.*
import com.unciv.scenario.server.ScenarioHttpServer
import com.unciv.testing.city.CityTestFixture
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException
import java.net.InetSocketAddress

/** Настоящий HTTP на петлевом интерфейсе с раздельными клиентами одной партии. */
class ScenarioHttpTest {
    /** Прерываем доставку после ответа сервера, сохраняя исходную команду для нового клиента. */
    @Test(timeout = 120000)
    fun reconnectAfterLostReplyPreservesAiTurnAndPersonalReceipts() {
        CityTestFixture().use {
            val setup = SimulationSetup.twoAi()
            setup.gameParameters.players.add(Player("Rome").apply { playerType = PlayerType.AI })
            val game = GameStarter.startNewGame(setup) { }
            val players = game.civilizations.filter { it.isMajorCiv() }
            val first = players.first()
            val last = players.last()
            first.playerType = PlayerType.Human
            last.playerType = PlayerType.Human
            game.currentPlayerCiv = first
            game.currentPlayer = first.civName
            game.turnPhase = TurnPhase.ACTIVE
            val a = ScenarioHttpServer.newToken()
            val b = ScenarioHttpServer.newToken()
            val watch = ScenarioHttpServer.newToken()
            val room = ScenarioGameSession(game)
            ScenarioHttpServer(InetSocketAddress("127.0.0.1", 0), room,
                mapOf(a to first.civName, b to last.civName, watch to null)).use { server ->
                server.start()
                val url = "http://127.0.0.1:${server.port}"
                val transport = UrlBattleHttpTransport(url)
                val unreliable = object : BattleHttpTransport {
                    override suspend fun request(method: String, path: String, body: String?, token: String?): String {
                        val response = transport.request(method, path, body, token)
                        if (method == "POST") throw IOException("Lost reply")
                        return response
                    }
                }
                runBlocking {
                    val sender = RemoteScenarioClient(unreliable, a)
                    val before = sender.read()
                    assertEquals(first.civName, before.viewer)
                    val request = sender.prepare(before, ScenarioAction.EndTurn)
                    assertEquals("Lost reply", runCatching { sender.submit(request) }.exceptionOrNull()?.message)
                    assertEquals(1, players[1].cities.size)
                    val position = game.decisionRandom.position
                    val reconnect = RemoteScenarioClient(url, a)
                    val after = reconnect.read()
                    assertEquals(last.civName, after.activePlayer)
                    assertEquals(ScenarioReply(1, 1), after.cursor.lastReply)
                    assertEquals(after.cursor.lastReply, reconnect.submit(request))
                    assertEquals(after, reconnect.read())
                    assertEquals(position, game.decisionRandom.position)
                    val second = RemoteScenarioClient(url, b)
                    val next = second.read()
                    assertEquals(last.civName, next.viewer)
                    assertEquals(ScenarioCursor(1, null), next.cursor)
                    val spectator = RemoteScenarioClient(url, watch)
                    val public = spectator.read()
                    assertTrue(public.tiles.isEmpty())
                    assertNull(public.gold)
                    assertNull(public.cursor.lastReply)
                    assertEquals(ScenarioRejection.SPECTATOR, spectator.submit(request).rejection)
                    assertEquals(ScenarioReply(1, 2), second.submit(second.prepare(next, ScenarioAction.EndTurn)))
                    assertEquals(first.civName, reconnect.read().activePlayer)
                    assertEquals(ScenarioReply(1, 1), reconnect.submit(request))
                    assertEquals(2L, reconnect.read().cursor.revision)
                }
            }
        }
    }

    /** Неизвестный токен и лишнее поле стороны не открывают карту и не занимают номер команды. */
    @Test(timeout = 60000)
    fun invalidAccessAndMalformedCommandLeaveSessionUntouched() {
        CityTestFixture().use { fixture ->
            fixture.foundCity()
            val room = ScenarioGameSession(fixture.game)
            val token = ScenarioHttpServer.newToken()
            ScenarioHttpServer(InetSocketAddress("127.0.0.1", 0), room,
                mapOf(token to fixture.civilization.civName)).use { server ->
                server.start()
                val transport = UrlBattleHttpTransport("http://127.0.0.1:${server.port}")
                runBlocking {
                    val client = RemoteScenarioClient(transport, token)
                    val original = client.read()
                    val stranger = RemoteScenarioClient(transport, ScenarioHttpServer.newToken())
                    assertEquals(401, (runCatching { stranger.read() }.exceptionOrNull() as BattleHttpException).status)
                    val body = ScenarioCodec.encode(client.prepare(original, ScenarioAction.EndTurn))
                    for ((invalid, status) in listOf(body.dropLast(1) + ",\"player\":\"Rome\"}" to 400,
                        "x".repeat(ScenarioCodec.MAX_REQUEST_BYTES + 1) to 413)) {
                        val error = runCatching { transport.request("POST", "/v1/scenario/command", invalid, token) }.exceptionOrNull()
                        assertEquals(status, (error as BattleHttpException).status)
                    }
                    assertEquals(original, client.read())
                }
            }
        }
    }
}
