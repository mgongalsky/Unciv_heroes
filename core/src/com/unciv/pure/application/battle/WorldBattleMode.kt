package com.unciv.pure.application.battle

/** Выбирает, кто ведёт тактический бой после проверки возможности атаки на карте. */
enum class WorldBattleMode {
    HUMAN_ATTACK, LOCAL_DEFENSE, AUTOMATIC;

    companion object {
        /** Команду атакующего человека по-прежнему может обслуживать сценарная сессия. */
        fun select(humanAttacker: Boolean, humanDefender: Boolean, localDefenseAvailable: Boolean) = when {
            humanAttacker -> HUMAN_ATTACK
            humanDefender && localDefenseAvailable -> LOCAL_DEFENSE
            else -> AUTOMATIC
        }
    }
}
