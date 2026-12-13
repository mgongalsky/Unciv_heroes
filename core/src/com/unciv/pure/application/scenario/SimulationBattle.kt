package com.unciv.pure.application.scenario

import com.unciv.pure.application.battle.BattleTermination

/** Итог столкновения до восстановления армий. Отсутствие владельца обозначает нейтральную сторону. */
data class SimulationBattle(
    val round: Int,
    val revision: Long,
    val seed: Long,
    val attacker: String,
    val defender: String?,
    val targetX: Float,
    val targetY: Float,
    val termination: BattleTermination?,
    val attackerWon: Boolean?,
    val attackerLosses: Long,
    val defenderLosses: Long
) {
    init {
        require(attackerLosses >= 0 && defenderLosses >= 0)
        require((termination == BattleTermination.VICTORY) == (attackerWon != null))
    }
}
