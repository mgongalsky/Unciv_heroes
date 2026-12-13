package com.unciv.logic.battle

import com.unciv.logic.map.MapUnit
import com.unciv.logic.map.TileInfo
import com.unciv.pure.application.battle.AssessBattleThreatUseCase
import com.unciv.pure.domain.army.IArmy

/** Снимает характеристики живых отрядов по правилам партии без запуска тактики и расхода случайности. */
object WorldBattleThreat {
    /** Оценивает только видимого противника по текущей численности армий и навыкам героев. */
    fun assess(hero: MapUnit, target: TileInfo): AssessBattleThreatUseCase.Result? {
        if (hero.currentTile.tileMap !== target.tileMap || target !in hero.civInfo.viewableTiles) return null
        val defender = Battle.getMapCombatantOfTile(target) ?: return null
        val opponent = (defender as? MapUnitCombatant)?.unit
        if (defender is MapUnitCombatant && defender.isInvisible(hero.civInfo) &&
                target !in hero.civInfo.viewableInvisibleUnitsTiles
        ) return null
        val army = when (defender) {
            is MapUnitCombatant -> defender.unit.army
            is CityCombatant -> defender.city.garrisonInfo
            else -> return null
        }
        val rules = hero.civInfo.gameInfo.ruleSet
        fun snapshot(source: IArmy) = source.getAllTroops().filterNotNull()
            .filter { it.currentAmount > 0 }.map { troop ->
                AssessBattleThreatUseCase.TroopSnapshot(
                    troop.currentAmount, troop.damage, troop.maxHealth, troop.speed,
                    if (troop.rangedStrength > 0) rules.units[troop.unitName]?.range ?: 2 else 0
                )
            }
        return AssessBattleThreatUseCase.execute(
            snapshot(hero.army), snapshot(army), hero.heroAttackSkill, hero.heroDefenseSkill,
            opponent?.heroAttackSkill ?: 0, opponent?.heroDefenseSkill ?: 0
        )
    }

    /** Применяет общий порог принятия боя к видимой цели. */
    fun shouldAttack(hero: MapUnit, target: TileInfo): Boolean =
            assess(hero, target)?.let(::isFavorable) == true

    /** ИИ принимает бой при положительной силе своей армии и не более сильном противнике. */
    fun isFavorable(threat: AssessBattleThreatUseCase.Result): Boolean =
            threat.attackerPower > 0 && threat.defenderToAttackerRatio <= 1.0
}
