package com.unciv.testing.characterization.scenario

import com.badlogic.gdx.Gdx
import com.unciv.UncivGame
import com.unciv.logic.GameStarter
import com.unciv.logic.civilization.PlayerType
import com.unciv.logic.map.MapSize
import com.unciv.logic.map.MapSizeNew
import com.unciv.models.metadata.GameSetupInfo
import com.unciv.models.metadata.Player
import com.unciv.models.simulation.Simulation
import com.unciv.models.simulation.SimulationStep
import com.unciv.pure.application.scenario.TurnStop
import com.unciv.testing.city.CityTestFixture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Исходные контракты отчёта и запуска автоматической партии на сгенерированной карте. */
@OptIn(kotlin.time.ExperimentalTime::class)
class SimulationFlowTest {
    /** Сводка учитывает в знаменателе и победу, и остановку по лимиту раундов. */
    @Test
    fun roundLimitContributesToWinRateDenominator() {
        CityTestFixture().use { fixture ->
            val game = fixture.game
            val simulation = Simulation(game)
            val limit = SimulationStep(game, TurnStop.LIMIT)
            val victory = game.ruleSet.victories.keys.first()
            assertTrue(game.recordVictory("Rome", victory))
            val result = SimulationStep(game, TurnStop.VICTORY)
            simulation.add(limit)
            simulation.add(result)
            simulation.getStats()

            assertNull(limit.winner)
            assertNull(limit.victoryType)
            assertEquals(game.victoryWinner, result.winner)
            assertEquals(game.victoryType, result.victoryType)
            assertEquals(1, simulation.winRate.getValue("Rome").value)
            assertTrue(simulation.toString().contains("50% total win rate"))
        }
    }

    /** До исправления повторный расчёт сводки удваивает число уже учтённых побед. */
    @Test
    fun repeatedStatisticsCurrentlyCountTheSameVictoryTwice() {
        CityTestFixture().use { fixture ->
            val game = fixture.game
            val simulation = Simulation(game)
            assertTrue(game.recordVictory("Rome", game.ruleSet.victories.keys.first()))
            simulation.add(SimulationStep(game, TurnStop.VICTORY))
            simulation.getStats()
            assertEquals(1, simulation.winRate.getValue("Rome").value)
            simulation.getStats()
            assertEquals(1, simulation.steps.size)
            assertEquals(2, simulation.winRate.getValue("Rome").value)
            assertTrue(simulation.toString().contains("200% total win rate"))
        }
    }

    /** Проверяет стартовые войска GnK и действия обеих сторон на сгенерированной карте без ввода. */
    @Test(timeout = 120000)
    fun generatedMapRunsTwoAiParticipantsWithoutInput() {
        CityTestFixture().use {
            val originalInput = Gdx.input
            try {
                Gdx.input = null
                val setup = GameSetupInfo().apply {
                    gameParameters.apply {
                        difficulty = "Chieftain"
                        noBarbarians = true
                        numberOfCityStates = 0
                        players = arrayListOf(
                            Player("China").apply { playerType = PlayerType.AI },
                            Player("Greece").apply { playerType = PlayerType.AI }
                        )
                    }
                    mapParameters.apply {
                        mapSize = MapSizeNew(MapSize.Tiny)
                        seed = 42L
                        noRuins = true
                        noNaturalWonders = true
                    }
                }
                val game = GameStarter.startNewGame(setup) { }
                game.gameParameters.victoryTypes.clear()
                val participants = game.civilizations.filter { civ -> civ.isMajorCiv() }
                assertEquals(
                    setOf("China", "Greece"),
                    participants.map { civ -> civ.civName }.toSet()
                )
                assertEquals(2, participants.size)
                assertTrue(participants.all { civ -> civ.playerType == PlayerType.AI })
                assertTrue(participants.none { civ -> civ.isDefeated() })
                assertEquals(42L, game.tileMap.mapParameters.seed)
                assertNull(UncivGame.Current.gameInfo)
                assertFalse(game.simulateUntilWin)
                val ids = mutableSetOf<Int>()
                for (civ in participants) {
                    val units = civ.getCivUnits().toList()
                    assertEquals(2, units.size)
                    assertTrue(civ.cities.isEmpty())
                    for (unit in units) {
                        assertEquals("Warrior", unit.name)
                        assertTrue(unit.isMonster)
                        assertFalse(unit.isCivilian())
                        assertTrue(unit.hasUnique(com.unciv.models.ruleset.unique.UniqueType.FoundCity))
                        assertTrue(ids.add(unit.id))
                    }
                }
                fun positions() = participants.associate { civ ->
                    civ.civName to civ.getCivUnits().associate { unit ->
                        unit.id to unit.currentTile.position.cpy()
                    }
                }

                val adapter = com.unciv.logic.WorldCommandAdapter(game)
                val initialRevision = adapter.stamp.revision
                var previous = positions()
                val moved = mutableSetOf<String>()
                println("M6-A start=$previous")
                for (round in 1..2) {
                    val result = SimulationStep(game, game.simulateUntil(round))
                    val current = positions()
                    for ((owner, units) in current) {
                        if (units.any { (id, position) ->
                                    val before = previous.getValue(owner)[id]
                                    before != null && before != position
                                }) moved.add(owner)
                    }
                    previous = current
                    println("M6-A seed=${game.tileMap.mapParameters.seed} round=${result.turns} stop=${result.stop} winner=${result.winner} commands=${adapter.stamp.revision - initialRevision} positions=$current")
                    assertEquals(TurnStop.LIMIT, result.stop)
                    assertEquals(round, result.turns)
                    assertEquals(game.turns, result.turns)
                    assertNull(result.winner)
                    assertNull(result.victoryType)
                    assertFalse(game.simulateUntilWin)
                }
                for (civ in participants) {
                    println(
                        "M6-A ${civ.civName} cities=${civ.cities.size} units=${
                            civ.getCivUnits().count()
                        } gold=${civ.gold}"
                    )
                    assertTrue(civ.cities.isEmpty())
                }
                assertTrue(
                    "Не зарегистрированы команды карты",
                    adapter.stamp.revision > initialRevision
                )
                assertEquals(setOf("China", "Greece"), moved)
                assertNull(UncivGame.Current.gameInfo)
                assertNull(Gdx.input)
            } finally {
                Gdx.input = originalInput
            }
        }
    }
}
