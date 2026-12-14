package com.unciv.logic.battle

import com.unciv.Constants
import com.unciv.logic.city.CityInfo
import com.unciv.logic.city.NeutralCityEntry
import com.unciv.logic.map.MapUnit
import com.unciv.pure.domain.city.NeutralCityEntryRules.Decision

/** Совместимый вход для нейтрального города. Бой и расход атаки принадлежат общей сессии карты. */
class NeutralCityBattleSession private constructor(private val session: WorldBattleSession) {
    val battleField get() = session.battleField
    val manager get() = session.manager
    val seed get() = session.seed

    fun consumeWorldAttack() = session.consumeWorldAttack()
    fun runAutomated(maxTurns: Int = 1_000) = session.runAutomated(maxTurns)

    companion object {
        /** Проверяет запуск с соседней клетки после завершения подхода к городу. */
        fun canStart(hero: MapUnit, city: CityInfo): Boolean =
            NeutralCityEntry.decision(city, hero) == Decision.FIGHT_GARRISON &&
                hero.currentMovement > Constants.minimumMovementEpsilon && hero.canAttack() &&
                hero.currentTile.aerialDistanceTo(city.getCenterTile()) == 1 &&
                city.getCenterTile().militaryUnit == null &&
                hero.army.getAllTroops().any { it != null && it.currentAmount > 0 }

        fun create(hero: MapUnit, city: CityInfo, seed: Long = 42L): NeutralCityBattleSession {
            require(canStart(hero, city)) { "Hero cannot attack this neutral garrison" }
            return NeutralCityBattleSession(
                WorldBattleSession.create(MapUnitCombatant(hero), CityCombatant(city), seed)
            )
        }
    }
}
