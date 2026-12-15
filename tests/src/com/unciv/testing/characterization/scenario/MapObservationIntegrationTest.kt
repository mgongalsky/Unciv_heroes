package com.unciv.testing.characterization.scenario

import com.unciv.logic.GameStarter
import com.unciv.logic.UncivFiles
import com.unciv.logic.civilization.PlayerType
import com.unciv.logic.map.MapVisualization
import com.unciv.models.metadata.GameParameters
import com.unciv.models.simulation.SimulationRunner
import com.unciv.models.simulation.SimulationSetup
import com.unciv.testing.city.CityTestFixture
import org.junit.Assert.*
import org.junit.Test

/** Проверяет настройку на настоящем игровом мире без создания графического экрана. */
class MapObservationIntegrationTest {
    /** Обзор включается для человека, не открывая клеток цивилизациям и не создавая контакта. */
    @Test fun observationChangesOnlyPresentation() {
        CityTestFixture().use {
            val setup = SimulationSetup.twoAi().apply { gameParameters.players.first().playerType = PlayerType.Human }
            val game = GameStarter.startNewGame(setup) { }
            val player = game.getCivilization("China")
            val rival = game.getCivilization("Greece")
            val unit = rival.getCivUnits().first { it.currentTile !in player.viewableTiles }
            val position = unit.currentTile.position
            val view = MapVisualization(game, player)
            val explored = player.exploredTiles.toSet()
            val visible = player.viewableTiles.toSet()
            val known = player.knows(rival)
            val rivalExplored = rival.exploredTiles.toSet()
            assertFalse(view.observingMap)
            assertFalse(view.isUnitPastVisible(unit))
            assertFalse(view.isAttackVisible(rival, position, position))
            game.gameParameters.showEntireMap = true
            assertTrue(view.observingMap)
            assertTrue(view.isUnitPastVisible(unit))
            assertTrue(view.isAttackVisible(rival, position, position))
            assertFalse(view.isUnitFutureVisible(unit))
            assertFalse(MapVisualization(game, rival).observingMap)
            assertEquals(explored, player.exploredTiles.toSet())
            assertEquals(visible, player.viewableTiles.toSet())
            assertEquals(known, player.knows(rival))
            assertEquals(rivalExplored, rival.exploredTiles.toSet())
            game.gameParameters.isOnlineMultiplayer = true
            assertFalse(view.observingMap)
            assertFalse(view.isUnitPastVisible(unit))
        }
    }

    /** Выбор принадлежит партии, сохраняется при загрузке и не меняет значения новой настройки. */
    @Test fun roundTripKeepsChoice() {
        CityTestFixture().use {
            assertFalse(GameParameters().showEntireMap)
            val setup = SimulationSetup.twoAi().apply { gameParameters.showEntireMap = true }
            val game = GameStarter.startNewGame(setup) { }
            val copy = game.clone()
            assertTrue(copy.gameParameters.showEntireMap)
            game.gameParameters.showEntireMap = false
            val loaded = UncivFiles.gameInfoFromString(UncivFiles.gameInfoToString(copy, true))
            assertTrue(loaded.gameParameters.showEntireMap)
            assertFalse(game.gameParameters.showEntireMap)
            assertFalse(GameParameters().showEntireMap)
        }
    }

    /** При одинаковом старте галочка не меняет команды, производство, сражения и исход хода ИИ. */
    @Test(timeout = 180000) fun sameAiJournalWithAndWithoutObservation() {
        CityTestFixture().use {
            fun world(enabled: Boolean) = GameStarter.startNewGame(SimulationSetup.twoAi().apply {
                gameParameters.showEntireMap = enabled
            }) { }
            val journal = SimulationRunner.run(world(false), 20)
            assertTrue(journal.commands.isNotEmpty())
            assertEquals(journal, SimulationRunner.replay(world(true), journal))
        }
    }
}
