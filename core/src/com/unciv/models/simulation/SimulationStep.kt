package com.unciv.models.simulation

import com.unciv.logic.GameInfo
import com.unciv.pure.application.scenario.TurnStop

/** Снимок результата прогона без повторного вычисления победы или изменения мира. */
class SimulationStep(gameInfo: GameInfo, val stop: TurnStop) {
    val turns = gameInfo.turns
    val currentPlayer = gameInfo.currentPlayer
    val winner = gameInfo.victoryWinner.takeIf { stop == TurnStop.VICTORY && it.isNotEmpty() }
    val victoryType = gameInfo.victoryType.takeIf { winner != null && it.isNotEmpty() }
}
