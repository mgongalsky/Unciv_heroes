package com.unciv.logic

import com.unciv.UncivGame
import com.unciv.logic.automation.civilization.NextTurnAutomation
import com.unciv.logic.civilization.PlayerType
import com.unciv.logic.story.StoryRuntime
import com.unciv.pure.application.scenario.EndTurn
import com.unciv.pure.application.scenario.TurnPhase
import com.unciv.pure.application.scenario.TurnSession
import com.unciv.pure.application.scenario.TurnStop
import com.unciv.pure.application.scenario.TurnWorld
import com.unciv.pure.domain.city.CityOwnership
import com.unciv.utils.debug

/** Связывает операции сессии с миром. Номер раунда, участник и фаза принадлежат GameInfo. */
internal class GameTurnAdapter(private val game: GameInfo) : TurnWorld {
    private val player get() = game.currentPlayerCiv
    override val size get() = game.civilizations.size
    override var index: Int
        get() = game.civilizations.indexOf(player)
        set(value) {
            game.currentPlayerCiv = game.civilizations[value]
            game.currentPlayer = player.civName
        }
    override var round: Int
        get() = game.turns
        set(value) { game.turns = value }
    override var phase: TurnPhase
        get() = game.turnPhase ?: when {
            // В старых сохранениях ход человека и остановившегося на победе ИИ уже начат.
            player.isPlayerCivilization() || game.victoryWinner.isNotEmpty() -> TurnPhase.ACTIVE
            else -> TurnPhase.READY
        }
        set(value) { game.turnPhase = value }
    override val manual: Boolean get() = player.playerType != PlayerType.AI &&
        (!game.gameParameters.isOnlineMultiplayer || (!player.isDefeated() &&
            (!player.isSpectator() || player.playerId == UncivGame.Current.settings.multiplayer.userId)))
    override val blocked get() = StoryRuntime.isBlocked(game)
    override val victory get() = game.shouldStopForVictory

    override fun begin() = player.startTurn()

    override fun automate() {
        if (player.isDefeated() && !player.isBarbarian()) return
        NextTurnAutomation.automateCivMoves(player)
        player.victoryManager.hasWon()
        if (!victory && player.isBarbarian() && !game.gameParameters.noBarbarians)
            game.barbarians.updateEncampments()
    }

    override fun finish() = player.endTurn()

    override fun completeRound() {
        for (city in game.getCities().filter { it.state.ownership == CityOwnership.Neutral })
            city.completeNeutralRound()
        if (UncivGame.Current.simulateUntilTurnForDebug != 0) debug("Starting simulation of turn %s", round)
    }

    override fun handOver() = game.onTurnHandOver()

    /** Отладочная перемотка заканчивается передачей человеку, симуляция останавливается строго на границе. */
    fun nextTurn(command: EndTurn): TurnStop {
        if (command != EndTurn(index, round, phase)) return TurnStop.STALE
        val debugUntil = UncivGame.Current.simulateUntilTurnForDebug
        val wasStopped = blocked || victory
        val result = if (game.simulateUntilWin) game.simulateUntil(game.simulateMaxTurns)
        else TurnSession(this).execute(command, debugUntil)
        if (!wasStopped && result == TurnStop.VICTORY) game.currentTurnStartTime =
                System.currentTimeMillis()
        if (result == TurnStop.VICTORY || result == TurnStop.LIMIT) game.simulateUntilWin = false
        if (debugUntil > 0 && round >= debugUntil && !wasStopped)
            UncivGame.Current.simulateUntilTurnForDebug = 0
        return result
    }
}
