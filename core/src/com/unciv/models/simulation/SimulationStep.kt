package com.unciv.models.simulation

import com.unciv.logic.GameInfo
import com.unciv.pure.application.scenario.SimulationJournal
import com.unciv.pure.application.scenario.TurnStop

/** Снимок результата прогона без повторного вычисления победы или изменения мира. */
class SimulationStep(
    gameInfo: GameInfo,
    val stop: TurnStop,
    val journal: SimulationJournal? = null
) {
    val turns = gameInfo.turns
    val currentPlayer = gameInfo.currentPlayer
    val winner = gameInfo.victoryWinner.takeIf { stop == TurnStop.VICTORY && it.isNotEmpty() }
    val victoryType = gameInfo.victoryType.takeIf { winner != null && it.isNotEmpty() }
    val losses = journal?.losses().orEmpty()
    val roundsPlayed = turns - (journal?.start?.stamp?.round ?: 0)

    init {
        if (journal != null) {
            require(journal.outcome.stop == stop && journal.outcome.stamp.round == turns)
            require(journal.outcome.winner == winner && journal.outcome.victoryType == victoryType)
        }
    }
}
