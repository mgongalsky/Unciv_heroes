package com.unciv.logic.automation

import com.unciv.logic.WorldCommandAdapter
import com.unciv.logic.automation.unit.BattleHelper
import com.unciv.logic.battle.Battle
import com.unciv.logic.battle.MapUnitCombatant
import com.unciv.logic.battle.WorldBattleThreat
import com.unciv.logic.map.MapUnit
import com.unciv.logic.map.PickupAdapter
import com.unciv.logic.map.TileInfo
import com.unciv.logic.map.Visitability
import com.unciv.pure.application.ai.PlanAiTurn.Goal
import com.unciv.pure.application.ai.PlanAiTurn.Task
import com.unciv.pure.domain.mapgeneration.AdventureRewards
import com.unciv.pure.domain.visitable.PickupKind

/** Снимает только видимые находки и исполняет выбранное действие через общие команды мира. */
internal object AdventureAiAdapter {
    fun goals(hero: MapUnit, reserved: Set<TileInfo>): List<Goal> {
        val civ = hero.civInfo
        val origin = hero.currentTile
        val result = mutableListOf<Goal>()
        val guarded = mutableMapOf<TileInfo, Int>()
        val research = civ.tech.currentTechnologyName() != null
        fun goal(task: Task, tile: TileInfo, reward: Int, ratio: Double? = null) = Goal(
            task, tile.position.x.toInt(), tile.position.y.toInt(), origin.aerialDistanceTo(tile),
            reward = reward, threatRatio = ratio
        )
        for (tile in civ.viewableTiles) {
            if (tile in reserved || tile.visitable?.visitability != Visitability.takeable ||
                !tile.isLand || tile.isImpassible() || hero.getDamageFromTerrain(tile) > 0) continue
            val kind = PickupKind.fromImprovement(tile.improvement) ?: continue
            val value = AdventureRewards.value(kind, civ.cities.isNotEmpty(), research)
            if (value == 0) continue
            val guards = PickupAdapter.guards(tile, hero).filter { it.currentTile in civ.viewableTiles }.toList()
            if (guards.isEmpty()) {
                if (tile === origin || hero.movement.canMoveTo(tile)) result.add(goal(Task.COLLECT, tile, value))
            } else if (guards.size == 1) {
                val target = guards.single().currentTile
                if (target !in reserved) guarded[target] = (guarded[target] ?: 0) + value
            }
        }
        for ((target, value) in guarded) {
            val threat = WorldBattleThreat.assess(hero, target) ?: continue
            if (!WorldBattleThreat.isFavorable(threat)) continue
            result.add(goal(Task.CLEAR_GUARD, target, value, threat.defenderToAttackerRatio))
        }
        return result
    }

    /** Бой проходит только с указанным защитником. При нехватке движения ищем свободный подход. */
    fun act(hero: MapUnit, task: Task, target: TileInfo): Boolean {
        val origin = hero.currentTile
        if (task == Task.COLLECT) {
            if (target === origin) {
                val adapter = WorldCommandAdapter(hero.civInfo.gameInfo)
                adapter.execute(hero.owner, adapter.visit(hero))
                return target.visitable == null
            }
            if (!hero.movement.canReach(target)) return false
            hero.movement.headTowards(target)
            return hero.isDestroyed || hero.currentTile !== origin
        }
        if (task != Task.CLEAR_GUARD || !hero.canAttack() || !WorldBattleThreat.shouldAttack(hero, target)) return false
        val attacker = MapUnitCombatant(hero)
        if (!BattleHelper.containsAttackableEnemy(target, attacker)) return false
        val attack = BattleHelper.getAttackableEnemies(hero, hero.movement.getDistanceToTiles(), listOf(target))
            .filter { hero.getDamageFromTerrain(it.tileToAttackFrom) == 0 }
            .sortedWith(compareByDescending<com.unciv.models.AttackableTile> { it.movementLeftAfterMovingToAttackTile }
                .thenBy { it.tileToAttackFrom.position.x }.thenBy { it.tileToAttackFrom.position.y })
            .firstOrNull()
        if (attack != null) {
            val before = hero.attacksThisTurn
            Battle.moveAndAttack(attacker, attack)
            return hero.isDestroyed || hero.currentTile !== origin || hero.attacksThisTurn != before || hero.currentMovement <= 0f
        }
        if (origin.aerialDistanceTo(target) == 1) return false
        val approach = target.neighbors.filter { it in hero.civInfo.viewableTiles && it.isLand &&
            it.visitable?.visitability != Visitability.takeable && hero.getDamageFromTerrain(it) == 0 && hero.movement.canMoveTo(it) }
            .sortedWith(compareBy<TileInfo> { origin.aerialDistanceTo(it) }.thenBy { it.position.x }.thenBy { it.position.y })
            .firstOrNull { hero.movement.canReach(it) } ?: return false
        hero.movement.headTowards(approach)
        return hero.isDestroyed || hero.currentTile !== origin
    }
}
