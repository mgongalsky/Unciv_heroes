package com.unciv.models.simulation

import com.unciv.logic.GameInfo
import com.unciv.logic.WorldCommandAdapter
import com.unciv.pure.application.scenario.*

/** Записывает решения настоящей сессии и проверяет их повтор на отдельно созданном мире. */
object SimulationRunner {
    fun run(
        game: GameInfo,
        roundLimit: Int,
        commandLimit: Long = Long.MAX_VALUE,
        rejectionLimit: Int = Int.MAX_VALUE
    ): SimulationJournal = execute(game, roundLimit, commandLimit, rejectionLimit, null)

    /** Вызывающий передаёт независимый мир в исходном состоянии журнала. */
    fun replay(game: GameInfo, journal: SimulationJournal): SimulationJournal = with(journal.start) {
        execute(game, roundLimit, commandLimit, rejectionLimit, journal)
    }

    private fun execute(
        game: GameInfo, roundLimit: Int, commandLimit: Long, rejectionLimit: Int,
        expected: SimulationJournal?
    ): SimulationJournal {
        require(roundLimit >= 0)
        check(game.simulationTrace == null && game.simulationBudget == null) { "Simulation already running" }
        val budget = SimulationBudget(commandLimit, rejectionLimit)
        val adapter = WorldCommandAdapter(game)
        val start = SimulationStart(
            SimulationJournal.RULES_VERSION, game.gameParameters.baseRuleset,
            game.gameParameters.mods.toList(), game.tileMap.mapParameters.seed,
            game.decisionRandom.position, adapter.stamp.copy(gameId = ""),
            roundLimit, commandLimit, rejectionLimit
        )
        val trace = SimulationTrace(expected)
        trace.begin(start)
        game.simulationTrace = trace
        try {
            val stop = game.simulateUntil(roundLimit, budget)
            val winner = game.victoryWinner.takeIf { stop == TurnStop.VICTORY && it.isNotEmpty() }
            val result = SimulationOutcome(
                stop, adapter.stamp.copy(gameId = ""), game.decisionRandom.position,
                winner, game.victoryType.takeIf { winner != null && it.isNotEmpty() },
                game.civilizations.sortedBy { it.civName }.map { civ ->
                    SimulationParticipant(
                        civ.civName, civ.isDefeated(), civ.gold,
                        civ.tech.techsResearched.sorted(), civ.policies.adoptedPolicies.sorted(),
                        civ.cities.sortedBy { it.name }.map { city ->
                            "${city.name} ${city.location} ${city.population.population} ${city.cityConstructions.currentConstructionFromQueue} ${city.cityConstructions.builtBuildings.sorted()}"
                        },
                        civ.getCivUnits().sortedBy { it.id }.map { unit ->
                            val p = unit.currentTile.position
                            WorldActor(unit.id, civ.civName, p.x, p.y, unit.currentMovement, unit.action)
                        }.toList()
                    )
                }
            )
            return trace.finish(start, result)
        } finally {
            game.simulationTrace = null
        }
    }
}
