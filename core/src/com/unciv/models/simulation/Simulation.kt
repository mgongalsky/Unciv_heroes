package com.unciv.models.simulation

import com.unciv.Constants
import com.unciv.logic.GameInfo
import com.unciv.logic.GameStarter
import com.unciv.models.metadata.GameSetupInfo
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlin.math.max
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.ExperimentalTime
import com.unciv.pure.application.scenario.TurnStop

@ExperimentalTime
class Simulation(
    private val newGameInfo: GameInfo,
    val simulationsPerThread: Int = 5,
    private val threadsNumber: Int = 1,
    private val maxTurns: Int = 1000
) {
    private val maxSimulations = threadsNumber * simulationsPerThread
    val civilizations = newGameInfo.civilizations.filter { it.civName != Constants.spectator }.map { it.civName }
    private var startTime: Long = 0
    private var endTime: Long = 0
    var steps = ArrayList<SimulationStep>()
    var winRate = mutableMapOf<String, MutableInt>()
    private var winRateByVictory = HashMap<String, MutableMap<String, MutableInt>>()
    private var avgSpeed = 0f
    private var avgDuration: Duration = Duration.ZERO
    private var totalTurns = 0
    private var totalDuration: Duration = Duration.ZERO
    private var stepCounter: Int = 0


    init{
        for (civ in civilizations) {
            this.winRate[civ] = MutableInt(0)
            winRateByVictory[civ] = mutableMapOf()
            for (victory in newGameInfo.ruleSet.victories.keys)
                winRateByVictory[civ]!![victory] = MutableInt(0)
        }
    }

    /** Снимок сценария содержит карту и назначения участников, но не исходный FileHandle. */
    private fun createWorld(): GameInfo {
        val map = newGameInfo.tileMap
        if (map.mapParameters.name.isNotEmpty() || map.scenarioPlayerSlots.isNotEmpty() ||
            map.scenarioCities.isNotEmpty() || map.story != null || map.scenarioVictorySettings != null
        ) return newGameInfo.clone().apply { setTransients() }
        return GameStarter.startNewGame(GameSetupInfo(newGameInfo)) { }
    }

    /** Каждый прогон получает собственный мир и абсолютную границу раунда. */
    fun start() = runBlocking {
        require(maxTurns >= 0)
        startTime = System.currentTimeMillis()
        val jobs = ArrayList<Job>()
        for (threadId in 1..threadsNumber) {
            jobs.add(launch(CoroutineName("simulation-${threadId}")) {
                repeat(simulationsPerThread) {
                    val gameInfo = createWorld()
                    val step = SimulationStep(gameInfo, gameInfo.simulateUntil(maxTurns))
                    when (step.stop) {
                        TurnStop.VICTORY -> printWinner(step)
                        TurnStop.LIMIT -> printDraw(step)
                        else -> println("Simulation stopped at turn ${step.turns} (${step.stop})")
                    }
                    updateCounter(threadId)
                    add(step)
                }
            })
        }
        for (job in jobs) job.join()
        endTime = System.currentTimeMillis()
    }

    @Suppress("UNUSED_PARAMETER")   // used when activating debug output
    @Synchronized fun add(step: SimulationStep, threadId: Int = 1) {
//        println("Thread $threadId: End simulation ($stepCounter/$maxSimulations)")
        steps.add(step)
    }

    @Suppress("UNUSED_PARAMETER")   // used when activating debug output
    @Synchronized fun updateCounter(threadId: Int = 1) {
        stepCounter++
//        println("Thread $threadId: Start simulation ($stepCounter/$maxSimulations)")
        println("Simulation step ($stepCounter/$maxSimulations)")
    }

    private fun printWinner(step: SimulationStep) {
        println("%s won %s victory on %d turn".format(
                step.winner,
                step.victoryType,
                step.turns
        ))
    }

    private fun printDraw(step: SimulationStep) {
        println("Max simulation %d turns reached : Draw".format(
                step.turns
        ))
    }

    fun getStats() {
        // win Rate
        steps.forEach {
            if (it.winner != null) {
                winRate[it.winner!!]!!.inc()
                winRateByVictory[it.winner!!]!![it.victoryType]!!.inc()
            }
        }
        totalTurns = steps.sumOf { it.turns }
        totalDuration = (endTime - startTime).milliseconds
        avgSpeed = totalTurns.toFloat() * 1000f / totalDuration.inWholeMilliseconds.coerceAtLeast(1L)
        avgDuration = totalDuration / steps.size.coerceAtLeast(1)
    }

    override fun toString(): String {
        var outString = ""
        for (civ in civilizations) {
            outString += "\n$civ:\n"
            val wins = winRate[civ]!!.value * 100 / max(steps.size, 1)
            outString += "$wins% total win rate \n"
            for (victory in newGameInfo.ruleSet.victories.keys) {
                val winsVictory = winRateByVictory[civ]!![victory]!!.value * 100 / max(winRate[civ]!!.value, 1)
                outString += "$victory: $winsVictory%    "
            }
             outString += "\n"
        }
        outString += "\nAverage speed: %.1f turns/s \n".format(avgSpeed)
        outString += "Average game duration: $avgDuration\n"
        outString += "Total time: $totalDuration\n"

        return outString
    }
}

