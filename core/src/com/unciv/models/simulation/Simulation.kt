package com.unciv.models.simulation

import com.unciv.Constants
import com.unciv.logic.GameInfo
import com.unciv.logic.GameStarter
import com.unciv.models.metadata.GameSetupInfo
import com.unciv.pure.application.scenario.TurnStop
import kotlin.time.Duration
import kotlin.time.Duration.Companion.nanoseconds
import kotlin.time.ExperimentalTime

/** Последовательная серия независимых миров. Число групп и повторов сохраняет размер серии старого API. */
@ExperimentalTime
class Simulation(
    private val newGameInfo: GameInfo,
    val simulationsPerThread: Int = 5,
    private val threadsNumber: Int = 1,
    private val maxTurns: Int = 1000,
    private val maxCommands: Long = Long.MAX_VALUE,
    private val maxConsecutiveRejections: Int = Int.MAX_VALUE
) {
    private val maxSimulations = threadsNumber.toLong() * simulationsPerThread
    val civilizations = newGameInfo.civilizations.filter { it.civName != Constants.spectator }.map { it.civName }
    var steps = ArrayList<SimulationStep>()
    var winRate = mutableMapOf<String, MutableInt>()
    private val winRateByVictory = mutableMapOf<String, MutableMap<String, MutableInt>>()
    private val losses = mutableMapOf<String?, Long>()
    private var avgSpeed = 0f
    private var avgDuration: Duration = Duration.ZERO
    private var totalDuration: Duration = Duration.ZERO
    private var stepCounter = 0L

    init {
        for (civ in civilizations) winRate[civ] = MutableInt(0)
    }

    /** У авторской карты исходные назначения и состояние хранятся в снимке мира. */
    private fun createWorld(): GameInfo {
        val map = newGameInfo.tileMap
        if (map.mapParameters.name.isNotEmpty() || map.scenarioPlayerSlots.isNotEmpty() ||
            map.scenarioCities.isNotEmpty() || map.scenarioHeroes.isNotEmpty() ||
            map.story != null || map.scenarioVictorySettings != null
        ) return newGameInfo.clone().apply { setTransients() }
        return GameStarter.startNewGame(GameSetupInfo(newGameInfo)) { }
    }

    /** Каждый повтор получает отдельный бюджет, журнал и поток решений. Время не входит в сравнение журналов. */
    fun start() {
        require(maxTurns >= 0 && maxCommands >= 0 && maxConsecutiveRejections > 0)
        require(threadsNumber >= 0 && simulationsPerThread >= 0)
        val started = System.nanoTime()
        try {
            repeat(threadsNumber) { group ->
                repeat(simulationsPerThread) {
                    val game = createWorld()
                    val journal = SimulationRunner.run(game, maxTurns, maxCommands, maxConsecutiveRejections)
                    val step = SimulationStep(game, journal.outcome.stop, journal)
                    add(step, group + 1)
                    updateCounter(group + 1)
                    println("seed=${journal.start.seed} round=${step.turns} stop=${step.stop} " +
                        "commands=${journal.commands.size} rng=${journal.outcome.randomPosition} " +
                        "battles=${journal.battles.size} winner=${step.winner} victory=${step.victoryType}")
                }
            }
        } finally {
            totalDuration += (System.nanoTime() - started).nanoseconds
        }
    }

    @Suppress("UNUSED_PARAMETER")
    @Synchronized fun add(step: SimulationStep, threadId: Int = 1) {
        steps.add(step)
    }

    @Suppress("UNUSED_PARAMETER")
    @Synchronized fun updateCounter(threadId: Int = 1) {
        stepCounter++
        println("Simulation step ($stepCounter/$maxSimulations)")
    }

    /** Повторный расчёт по тем же журналам сохраняет число побед и потерь. */
    @Synchronized
    fun getStats() {
        winRate.values.forEach { it.set(0) }
        winRateByVictory.clear()
        losses.clear()
        for (step in steps) {
            for ((owner, count) in step.losses) losses[owner] = (losses[owner] ?: 0L) + count
            val winner = step.winner ?: continue
            winRate.getOrPut(winner) { MutableInt() }.inc()
            val type = step.victoryType ?: continue
            winRateByVictory.getOrPut(winner) { mutableMapOf() }.getOrPut(type) { MutableInt() }.inc()
        }
        val rounds = steps.sumOf { it.roundsPlayed.toLong() }
        avgSpeed = rounds.toFloat() * 1000f / totalDuration.inWholeMilliseconds.coerceAtLeast(1L)
        avgDuration = totalDuration / steps.size.coerceAtLeast(1)
    }

    /** Доля побед рассчитывается среди партий с победителем. Потери учитываются при любой причине остановки. */
    @Synchronized
    override fun toString(): String {
        val completed = steps.count { it.winner != null }
        val stops = steps.groupingBy { it.stop }.eachCount()
        return buildString {
            appendLine("Simulations: ${steps.size}, completed: $completed")
            for (stop in TurnStop.values()) {
                val count = stops[stop] ?: continue
                appendLine("$stop: $count")
            }
            for (civ in (civilizations + winRate.keys + losses.keys.filterNotNull()).distinct()) {
                val wins = winRate[civ]?.value ?: 0
                appendLine("$civ:")
                appendLine("Wins: $wins")
                appendLine("Troop losses: ${losses[civ] ?: 0L}")
                if (completed == 0) appendLine("Win rate: n/a")
                else appendLine("${wins.toLong() * 100 / completed}% win rate among completed games")
                for ((type, count) in winRateByVictory[civ].orEmpty().toSortedMap()) {
                    if (count.value > 0) appendLine("$type: ${count.value}")
                }
            }
            losses[null]?.let { appendLine("Neutral troop losses: $it") }
            appendLine("Average speed: %.1f turns/s".format(avgSpeed))
            appendLine("Average game duration: $avgDuration")
            appendLine("Total time: $totalDuration")
        }
    }
}
