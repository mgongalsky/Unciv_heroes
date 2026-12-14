package com.unciv.app.desktop

import com.unciv.UncivGame
import com.unciv.UncivGameParameters
import com.unciv.logic.GameStarter
import com.unciv.models.metadata.GameSettings
import com.unciv.models.ruleset.RulesetCache
import com.unciv.models.simulation.Simulation
import com.unciv.models.simulation.SimulationSetup
import com.unciv.models.skins.SkinCache
import com.unciv.models.tilesets.TileSetCache
import com.unciv.utils.Log
import kotlin.time.ExperimentalTime

/** Безграфический запуск двух ИИ. Позиционные аргументы задают seed, предел раундов и число повторов. */
internal object ConsoleLauncher {
    @ExperimentalTime
    @JvmStatic
    fun main(arg: Array<String>) {
        require(arg.size <= 3) { "Usage: ConsoleLauncher [seed [roundLimit [repetitions]]]" }
        val seed = arg.getOrNull(0)?.toLong() ?: 42L
        val roundLimit = arg.getOrNull(1)?.toInt() ?: 100
        val repetitions = arg.getOrNull(2)?.toInt() ?: 1
        require(seed != 0L && roundLimit >= 0 && repetitions > 0) {
            "Expected a non-zero seed, a non-negative round limit and a positive repetition count"
        }
        Log.backend = DesktopLogBackend()
        UncivGame.Current = UncivGame(UncivGameParameters(consoleMode = true))
        UncivGame.Current.settings = GameSettings().apply {
            showTutorials = false
            turnsBetweenAutosaves = 10000
        }
        RulesetCache.loadRulesets(true)
        TileSetCache.loadTileSetConfigs(true)
        SkinCache.loadSkinConfigs(true)

        val setup = SimulationSetup.twoAi(seed)
        val game = GameStarter.startNewGame(setup) { }
        println("seed=$seed roundLimit=$roundLimit repetitions=$repetitions victories=${game.gameParameters.victoryTypes}")
        val simulation = Simulation(game, simulationsPerThread = repetitions, maxTurns = roundLimit)
        simulation.start()
        simulation.getStats()
        println(simulation)
    }
}
