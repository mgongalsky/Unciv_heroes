package com.unciv.pure.application.scenario

import com.unciv.pure.application.battle.BattleTermination

/** Координирует завершение одного боя на игровом потоке. Армиями и картой владеет адаптер. */
class WorldBattleLifecycle(
    private val spendAttack: () -> Unit,
    private val finishArmies: () -> Unit,
    private val applyOutcome: (winnerIsAttacker: Boolean?) -> Unit
) {
    private var paid = false
    private var finished = false
    private var running = false

    /** Закрытие экрана может списать атаку раньше обработчика результата. */
    fun consumeWorldAttack() {
        if (paid || running || finished) return
        running = true
        try {
            payOnce()
        } finally {
            running = false
        }
    }

    private fun payOnce() {
        if (paid) return
        paid = true
        spendAttack()
    }

    /** Только подтверждённый боевой исход меняет состав участников на мировой карте. */
    fun finish(termination: BattleTermination, winnerIsAttacker: Boolean?): Boolean {
        if (finished || running) return false
        require((termination == BattleTermination.VICTORY) == (winnerIsAttacker != null)) {
            "Only a victory has a winning side"
        }
        if (!interrupt()) return false
        when (termination) {
            BattleTermination.VICTORY, BattleTermination.MUTUAL_DEFEAT -> applyOutcome(
                winnerIsAttacker
            )

            BattleTermination.MAX_TURNS, BattleTermination.STALEMATE, BattleTermination.NO_CURRENT_TROOP -> Unit
        }
        return true
    }

    /** При досрочном выходе обе стороны остаются на карте. */
    fun interrupt(): Boolean {
        if (finished || running) return false
        finished = true
        payOnce()
        finishArmies()
        return true
    }
}
