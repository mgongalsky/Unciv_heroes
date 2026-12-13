package com.unciv.logic.automation.unit

import com.unciv.Constants
import com.unciv.logic.battle.Battle
import com.unciv.logic.battle.CityCombatant
import com.unciv.logic.battle.ICombatant
import com.unciv.logic.battle.MapUnitCombatant
import com.unciv.logic.battle.WorldBattleThreat
import com.unciv.logic.city.NeutralCityEntry
import com.unciv.logic.map.MapUnit
import com.unciv.logic.map.TileInfo
import com.unciv.models.AttackableTile
import com.unciv.models.ruleset.unique.UniqueType
import com.unciv.pure.domain.city.CityOwnership
import com.unciv.pure.domain.city.NeutralCityEntryRules
import com.unciv.pure.domain.pathfinding.PathsToTilesWithinTurn

/** Общий поиск видимых целей мировой карты для игрока, сюжета и автоматизации. */
object BattleHelper {
    fun tryAttackNearbyEnemy(unit: MapUnit, stayOnTile: Boolean = false): Boolean {
        if (!unit.canAttack() || unit.hasUnique(UniqueType.CannotAttack)) return false
        val targets = getAttackableEnemies(unit, unit.movement.getDistanceToTiles(), stayOnTile = stayOnTile)
        val target = chooseAttackTarget(unit, targets) ?: return false
        Battle.moveAndAttack(MapUnitCombatant(unit), target)
        return unit.isDestroyed || unit.currentMovement == 0f
    }

    /** На карте герой подходит вплотную. Дальность стрельбы отрядов действует на тактическом поле. */
    fun getAttackableEnemies(
        unit: MapUnit,
        unitDistanceToTiles: PathsToTilesWithinTurn<TileInfo>,
        tilesToCheck: List<TileInfo>? = null,
        stayOnTile: Boolean = false
    ): ArrayList<AttackableTile> {
        val result = arrayListOf<AttackableTile>()
        if (unit.isDestroyed || !unit.canAttack() || unit.isCivilian() || unit.baseUnit.movesLikeAirUnits() ||
                unit.hasUnique(UniqueType.CannotAttack) || unit.army.getAllTroops()
                    .none { it != null && it.currentAmount > 0 }
        ) return result
        val attacker = MapUnitCombatant(unit)
        val allowed = tilesToCheck?.toHashSet()
        val checked = hashMapOf<TileInfo, Boolean>()
        fun addFrom(position: TileInfo, remaining: Float) {
            if (remaining <= Constants.minimumMovementEpsilon) return
            if (position !== unit.currentTile && !unit.movement.canMoveTo(position)) return
            for (tile in position.getTilesInDistance(1)) {
                if (position.aerialDistanceTo(tile) != 1) continue
                if (allowed != null && tile !in allowed) continue
                if (tile !in unit.civInfo.viewableTiles) continue
                if (checked.getOrPut(tile) { containsAttackableEnemy(tile, attacker) })
                    result.add(AttackableTile(position, tile, remaining))
            }
        }
        addFrom(unit.currentTile, unit.currentMovement)
        if (!stayOnTile) for ((tile, distance) in unitDistanceToTiles) {
            if (tile !== unit.currentTile) addFrom(
                tile,
                unit.currentMovement - distance.totalDistance
            )
        }
        return result
    }

    /** Проверяет тип цели, отношение сторон и ограничения правил. Видимость проверяется до перебора целей. */
    fun containsAttackableEnemy(tile: TileInfo, combatant: ICombatant): Boolean {
        val hero = (combatant as? MapUnitCombatant)?.unit ?: return false
        if (hero.currentTile.tileMap !== tile.tileMap || hero.isCivilian() || hero.baseUnit.movesLikeAirUnits()) return false
        if (hero.isEmbarked() && !combatant.hasUnique(UniqueType.AttackOnSea) && (tile.isWater || combatant.isRanged())) return false
        val target = Battle.getMapCombatantOfTile(tile) ?: return false
        if (target is CityCombatant && target.city.state.ownership == CityOwnership.Neutral) {
            if (!hero.canAttack() || NeutralCityEntry.decision(target.city, hero) != NeutralCityEntryRules.Decision.FIGHT_GARRISON ||
                hero.army.getAllTroops().none { it != null && it.currentAmount > 0 }) return false
        } else {
            if (target is MapUnitCombatant && (target.unit.isDestroyed || target.unit.isCivilian() ||
                    target.unit.army.getAllTroops().none { it != null && it.currentAmount > 0 })) return false
            if (target.getCivInfo() === hero.civInfo) return false
            if (!(target is MapUnitCombatant && target.unit.isMonster) && !hero.civInfo.isAtWarWith(target.getCivInfo())) return false
        }
        if (combatant.isLandUnit() && combatant.isMelee() && !combatant.hasUnique(UniqueType.LandUnitEmbarkation) && tile.isWater) return false
        if (hero.hasUnique(UniqueType.CanOnlyAttackUnits) &&
            hero.getMatchingUniques(UniqueType.CanOnlyAttackUnits).none { target.matchesCategory(it.params[0]) }) return false
        val tileFilters = hero.getMatchingUniques(UniqueType.CanOnlyAttackTiles)
        if (tileFilters.any() && tileFilters.none { tile.matchesFilter(it.params[0]) }) return false
        return tile.isCityCenter() || !target.isInvisible(hero.civInfo) || tile in hero.civInfo.viewableInvisibleUnitsTiles
    }

    fun tryDisembarkUnitToAttackPosition(unit: MapUnit): Boolean {
        if (!unit.baseUnit.isMelee() || !unit.baseUnit.isLandUnit() || !unit.isEmbarked()) return false
        val targets = getAttackableEnemies(unit, unit.movement.getDistanceToTiles()).filter { it.tileToAttackFrom.isLand }
        val position = chooseAttackTarget(unit, targets)?.tileToAttackFrom ?: return false
        return unit.currentTile === position || unit.movement.moveToChosenTile(position)
    }

    /** Среди посильных целей предпочитаем пустой город, затем полевые армии и защищённые города. */
    private fun chooseAttackTarget(unit: MapUnit, targets: List<AttackableTile>): AttackableTile? {
        val estimates = targets.map { it.tileToAttack }.distinct()
            .associateWith { WorldBattleThreat.assess(unit, it) }
        return targets.asSequence().filter {
            val threat = estimates[it.tileToAttack] ?: return@filter false
            WorldBattleThreat.isFavorable(threat) && unit.getDamageFromTerrain(it.tileToAttackFrom) < unit.health
        }.minWithOrNull(compareBy<AttackableTile> {
            when {
                !it.tileToAttack.isCityCenter() -> 1
                estimates[it.tileToAttack]?.defenderPower == 0 -> 0
                else -> 2
            }
        }.thenBy { estimates[it.tileToAttack]?.defenderPower }
            .thenByDescending { it.movementLeftAfterMovingToAttackTile }
            .thenBy { it.tileToAttack.position.x }.thenBy { it.tileToAttack.position.y }
            .thenBy { it.tileToAttackFrom.position.x }.thenBy { it.tileToAttackFrom.position.y })
    }
}
