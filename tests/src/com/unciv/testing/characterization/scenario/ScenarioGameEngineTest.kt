package com.unciv.testing.characterization.scenario

import com.unciv.logic.GameInfo
import com.unciv.logic.GameStarter
import com.unciv.logic.WorldCommandAdapter
import com.unciv.logic.civilization.PlayerType
import com.unciv.logic.multiplayer.ScenarioGameEngine
import com.unciv.models.metadata.Player
import com.unciv.models.simulation.SimulationSetup
import com.unciv.pure.application.scenario.OrderedScenarioSession
import com.unciv.pure.application.scenario.TurnPhase
import com.unciv.pure.application.scenario.TurnStop
import com.unciv.scenario.protocol.*
import com.unciv.testing.city.CityTestFixture
import org.junit.Assert.*
import org.junit.Test

/** Сопоставляет серверную сессию и обычную передачу хода на одной сгенерированной карте. */
class ScenarioGameEngineTest {
    /** Сохраняем порядок генератора карты и назначаем людей по обе стороны от действующего ИИ. */
    private fun mixedGame(): GameInfo {
        val setup = SimulationSetup.twoAi()
        setup.gameParameters.players.add(Player("Rome").apply { playerType = PlayerType.AI })
        val game = GameStarter.startNewGame(setup) { }
        val participants = game.civilizations.filter { it.isMajorCiv() }
        assertEquals(3, participants.size)
        participants.first().playerType = PlayerType.Human
        participants.last().playerType = PlayerType.Human
        game.currentPlayerCiv = participants.first()
        game.currentPlayer = participants.first().civName
        game.turnPhase = TurnPhase.ACTIVE
        return game
    }

    /** На нулевом ходу ИИ основывает столицу, а повтор команды не завершает ход второго человека. */
    @Test(timeout = 120000)
    fun endTurnRunsAiOnceAndStopsAtNextHumanWithoutMusic() {
        CityTestFixture().use {
            val game = mixedGame()
            val players = game.civilizations.filter { it.isMajorCiv() }
            val engine = ScenarioGameEngine(game)
            val session = OrderedScenarioSession(engine)
            val request = ScenarioRequest(ScenarioProtocol.VERSION, 1, 0, ScenarioAction.EndTurn)
            val first = players.first().civName
            assertEquals(first, engine.activePlayer)
            val reply = session.submit(first, request)
            assertEquals(ScenarioReply(1, 1), reply)
            assertEquals(players.last().civName, engine.activePlayer)
            assertEquals(1, players[1].cities.size)
            val stamp = WorldCommandAdapter(game).stamp
            val position = game.decisionRandom.position
            assertEquals(reply, session.submit(first, request))
            assertEquals(stamp, WorldCommandAdapter(game).stamp)
            assertEquals(position, game.decisionRandom.position)
            assertEquals(ScenarioCursor(1, null), session.cursor(players.last().civName))
        }
    }

    /** Одинаковая передача через локальный и серверный входы даёт одинаковые решения и экономику. */
    @Test(timeout = 120000)
    fun serverAndLocalTurnAgreeAcrossAi() {
        CityTestFixture().use {
            val game = mixedGame()
            game.turns = 1
            val local = game.clone().apply { setTransients() }
            val player = game.currentPlayer
            assertEquals(TurnStop.HUMAN, local.nextTurn())
            val session = OrderedScenarioSession(ScenarioGameEngine(game))
            val request = ScenarioRequest(ScenarioProtocol.VERSION, 1, 0, ScenarioAction.EndTurn)
            assertEquals(ScenarioReply(1, 1), session.submit(player, request))
            assertEquals(WorldCommandAdapter(local).stamp, WorldCommandAdapter(game).stamp)
            assertEquals(local.decisionRandom.position, game.decisionRandom.position)
            for (civ in local.civilizations) {
                val remote = game.getCivilization(civ.civName)
                assertEquals(civ.gold, remote.gold)
                assertEquals(civ.cities.map { it.location }, remote.cities.map { it.location })
                assertEquals(civ.getCivUnits().associate { it.id to it.currentTile.position },
                    remote.getCivUnits().associate { it.id to it.currentTile.position })
            }
        }
    }

    /** Запрос с чужим героем отклоняется до расчёта маршрута и не меняет историю мира. */
    @Test(timeout = 120000)
    fun otherPlayersHeroCannotBeMoved() {
        CityTestFixture().use {
            val game = mixedGame()
            val other = game.civilizations.last { it.isMajorCiv() }.getCivUnits().first()
            val before = WorldCommandAdapter(game).stamp
            val location = other.currentTile
            val session = OrderedScenarioSession(ScenarioGameEngine(game))
            val request = ScenarioRequest(ScenarioProtocol.VERSION, 1, 0,
                ScenarioAction.Move(other.id, ScenarioPoint(0, 0)))
            assertEquals(ScenarioReply(1, 0, ScenarioRejection.INVALID_ACTION), session.submit(game.currentPlayer, request))
            assertSame(location, other.currentTile)
            assertEquals(before, WorldCommandAdapter(game).stamp)
        }
    }

    /** Исследованная клетка хранит старое улучшение, а скрытые юниты и новое улучшение остаются на сервере. */
    @Test(timeout = 120000)
    fun fogUsesRememberedImprovementAndHidesCurrentUnits() {
        CityTestFixture().use {
            val game = mixedGame()
            val viewer = game.currentPlayerCiv
            val other = game.civilizations.last { it.isMajorCiv() }
            val unit = other.getCivUnits().first { it.currentTile !in viewer.viewableTiles }
            val tile = unit.currentTile
            val point = ScenarioPoint(tile.position.x.toInt(), tile.position.y.toInt())
            val room = com.unciv.logic.multiplayer.ScenarioGameSession(game)
            viewer.exploredTiles.remove(tile.position)
            assertFalse(room.read(viewer.civName).tiles.any { it.position == point })
            viewer.exploredTiles.add(tile.position.cpy())
            viewer.lastSeenImprovement[tile.position.cpy()] = "Farm"
            tile.improvement = "Mine"
            val old = room.read(viewer.civName)
            assertEquals(
                ScenarioTile(point, false, "Farm"),
                old.tiles.single { it.position == point })
            val own = room.read(other.civName).tiles.single { it.position == point }
            assertTrue(own.visible)
            assertEquals("Mine", own.improvement)
            assertEquals(unit.currentMovement, own.units.single { it.id == unit.id }.movement)
            tile.improvement = null
            assertEquals("Mine", own.improvement)
            assertEquals(viewer.gold, old.gold)
        }
    }

    /** Сцена адресована одному человеку. Другой человек, ИИ и наблюдатель не получают содержимое события. */
    @Test(timeout = 120000)
    fun sceneAndReceiptBelongOnlyToTheAssignedParticipant() {
        CityTestFixture().use {
            val game = mixedGame()
            val players = game.civilizations.filter { it.isMajorCiv() }
            val first = players.first().civName
            game.tileMap.story = com.unciv.pure.domain.story.StoryScenario()
            game.storyProgress.pending.add(com.unciv.pure.domain.story.PendingStoryEffect().apply {
                sequence = 7
                effect.kind = com.unciv.pure.domain.story.StoryEffectKind.Cinematic
                effect.reference = "private-intro"
                event.ownerName = first
            })
            val room = com.unciv.logic.multiplayer.ScenarioGameSession(game)
            assertEquals(
                ScenarioScene(7, "private-intro", true, null, emptyList()),
                room.read(first).scene
            )
            assertNull(room.read(players.last().civName).scene)
            val answer = ScenarioRequest(
                ScenarioProtocol.VERSION,
                1,
                0,
                ScenarioAction.Answer(7, null, true)
            )
            for (viewer in listOf(null, "unknown", players[1].civName)) {
                val snapshot = room.read(viewer)
                assertNull(snapshot.viewer)
                assertNull(snapshot.gold)
                assertNull(snapshot.scene)
                assertTrue(snapshot.tiles.isEmpty())
                assertEquals(ScenarioRejection.SPECTATOR, room.submit(viewer, answer).rejection)
            }
            val reply = room.submit(first, answer)
            assertEquals(ScenarioReply(1, 1), reply)
            assertEquals(reply, room.submit(first, answer))
            assertNull(room.read(first).scene)
            assertEquals(ScenarioCursor(1, reply), room.read(first).cursor)
            assertEquals(ScenarioCursor(1, null), room.read(players.last().civName).cursor)
            assertEquals(ScenarioCursor(1, null), room.read(null).cursor)
            assertEquals(1L, game.storyProgress.revision)
        }
    }
}
