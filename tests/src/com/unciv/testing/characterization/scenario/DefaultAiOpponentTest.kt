package com.unciv.testing.characterization.scenario

import com.badlogic.gdx.files.FileHandle
import com.unciv.logic.GameStarter
import com.unciv.logic.MapSaver
import com.unciv.logic.automation.AiStrategy
import com.unciv.logic.civilization.PlayerType
import com.unciv.models.simulation.SimulationSetup
import com.unciv.pure.domain.ai.AiPlayStyle
import com.unciv.testing.city.CityTestFixture
import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** Обычная передача хода от человека компьютеру без запуска симулятора и статистики. */
class DefaultAiOpponentTest {
    /** Компьютер исследует карту и основывает город, пока человек только завершает ходы. */
    @Test(timeout = 180000)
    fun scoutExpandsAgainstHumanWithoutReport() {
        CityTestFixture().use {
            val file = FileHandle(
                listOf(".", "android/assets", "../android/assets")
                    .map { File(it, "maps/Campaign01-13") }.first { it.isFile }.canonicalFile
            )
            val slots = MapSaver.loadScenarioPlayerSlots(file)
            val parameters = MapSaver.loadMapParameters(file)
            val setup = SimulationSetup.twoAi(parameters.seed).apply {
                mapFile = file
                mapParameters.name = parameters.name
                gameParameters.noBarbarians = false
                gameParameters.players.first().playerType = PlayerType.Human
                gameParameters.players.forEachIndexed { index, player ->
                    player.scenarioSlotId = slots[index].id
                }
            }
            val game = GameStarter.startNewGame(setup) { }
            val human = game.getCivilization("China")
            val ai = game.getCivilization("Greece")
            assertSame(human, game.currentPlayerCiv)
            assertEquals(PlayerType.Human, human.playerType)
            assertEquals(PlayerType.AI, ai.playerType)
            assertNull(game.aiMatchReport)
            assertTrue(game.aiStyleOverrides.isEmpty())
            assertNull(AiStrategy.styleFor(human))
            assertEquals(AiPlayStyle.SCOUT, AiStrategy.styleFor(ai))
            assertEquals(1, ai.cities.size)
            val initial = ai.citiesCreated
            val explored = game.tileMap.values.count { ai.hasExplored(it) }
            fun positions() =
                    human.getCivUnits().associate { it.id to it.currentTile.position.cpy() }

            val humanUnits = positions().toMutableMap()
            assertTrue(humanUnits.isNotEmpty())
            // Проверяем вход из клиента, затем продолжаем ту же сессию без музыкального контроллера.
            val engine = com.unciv.logic.multiplayer.ScenarioGameEngine(game)
            for (turn in 1..50) {
                if (turn == 1) {
                    assertEquals(
                        com.unciv.pure.application.scenario.TurnStop.HUMAN,
                        game.nextTurn()
                    )
                } else {
                    assertTrue(
                        engine.execute(
                            human.civName,
                            com.unciv.scenario.protocol.ScenarioAction.EndTurn
                        )
                    )
                }
                assertSame(human, game.currentPlayerCiv)
                assertEquals(human.civName, engine.activePlayer)
                assertEquals(turn, game.turns)
                // Город может выпустить новых юнитов. Каждого проверяем с момента появления.
                val current = positions()
                for ((id, position) in humanUnits) {
                    assertEquals("Ход $turn, юнит человека $id", position, current[id])
                }
                humanUnits.putAll(current)
                if (ai.citiesCreated > initial) break
            }
            assertTrue(game.tileMap.values.count { ai.hasExplored(it) } > explored)
            assertTrue(ai.citiesCreated > initial)
            assertTrue(ai.cities.size >= 2)
            assertEquals(1, human.cities.size)
            assertNull(game.aiMatchReport)
        }
    }
}
