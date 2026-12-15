package com.unciv.logic.automation

import com.unciv.logic.automation.unit.BattleHelper
import com.unciv.logic.battle.WorldBattleThreat
import com.unciv.logic.civilization.CivilizationInfo
import com.unciv.logic.civilization.diplomacy.DiplomacyFlags
import com.unciv.logic.map.MapUnit
import com.unciv.logic.map.TileInfo
import com.unciv.models.ruleset.unique.UniqueType
import com.unciv.pure.domain.ai.ArmyBudget
import com.unciv.pure.domain.ai.CampaignPolicy

/** Выбирает среди известных крупных соперников независимо от того, кто ими управляет. */
internal object AiCampaign {
    private fun rivals(civ: CivilizationInfo) = civ.getKnownCivs().filter {
        it !== civ && it.isMajorCiv() && !it.isSpectator() && !it.isDefeated()
    }

    /** Во время войны с крупной цивилизацией не начинаем второй поход. */
    fun diplomacy(civ: CivilizationInfo) {
        if (civ.cities.isEmpty()) return
        val known = rivals(civ)
        if (known.any { civ.isAtWarWith(it) }) return
        val ready = civ.getCivUnits().count { unit ->
            !unit.isDestroyed && unit.isMilitary() && unit.baseUnit.isLandUnit() && !unit.isTransported &&
                !unit.hasUnique(UniqueType.CannotAttack) && unit.army.getAllTroops().any { it != null && it.currentAmount > 0 }
        }
        for (rival in known.sortedBy { it.civName }) {
            val diplomacy = civ.getDiplomacyManager(rival)
            val allowed = diplomacy.canDeclareWar() && !diplomacy.hasFlag(DiplomacyFlags.DeclarationOfFriendship)
            if (!CampaignPolicy.canStart(allowed, rival.cities.any { civ.hasExplored(it.location) }, ready)) continue
            diplomacy.declareWar()
            civ.gameInfo.aiMatchReport?.record(civ.civName, "declaredWar", civ.gameInfo.turns)
            return
        }
    }

    /** При отсутствии известной цели возвращаем управление разведке. */
    fun advance(unit: MapUnit, reserved: MutableSet<TileInfo>): Boolean {
        val civ = unit.civInfo
        val game = civ.gameInfo
        val origin = unit.currentTile
        val enemies = rivals(civ).filter { civ.isAtWarWith(it) }
        val targets = enemies.flatMap { it.cities }.filter { civ.hasExplored(it.location) }
            .map { it.getCenterTile() }.sortedWith(compareBy<TileInfo> { origin.aerialDistanceTo(it) }
                .thenBy { it.position.x }.thenBy { it.position.y })
        if (enemies.isNotEmpty() && unit.canAttack()) {
            val attacks = unit.attacksThisTurn
            BattleHelper.tryAttackNearbyEnemy(unit)
            if (unit.isDestroyed || unit.attacksThisTurn != attacks || unit.currentTile !== origin ||
                unit.currentMovement <= 0f || game.shouldStopForVictory) return true
        }
        fun approach(destination: TileInfo, event: String): Boolean {
            if (destination === origin || destination in reserved || !unit.movement.canMoveTo(destination) ||
                unit.getDamageFromTerrain(destination) > 0 || !unit.movement.canReach(destination)) return false
            unit.movement.headTowards(destination)
            if (!unit.isDestroyed && unit.currentTile === origin) return false
            reserved.add(destination)
            game.aiMatchReport?.record(civ.civName, event, game.turns)
            return true
        }
        val troops = unit.army.getAllTroops()
        val nearby = targets.any { origin.aerialDistanceTo(it) <= 3 && it in civ.viewableTiles && WorldBattleThreat.shouldAttack(unit, it) }
        if (CampaignPolicy.needsReinforcement(troops.sumOf { it?.currentAmount ?: 0 }, troops.any { it == null }, nearby)) {
            val cities = civ.cities.filter { city ->
                val tile = city.getCenterTile()
                tile.militaryUnit == null && (enemies.isNotEmpty() || origin.aerialDistanceTo(tile) <= 5) &&
                    ArmyBudget.reinforcement(city.garrisonInfo.getAllTroops().map { it?.currentAmount ?: 0 }) != null
            }.sortedBy { origin.aerialDistanceTo(it.getCenterTile()) }
            for (city in cities) if (approach(city.getCenterTile(), "returnForTroops")) return true
        }
        for (target in targets) {
            if (target in civ.viewableTiles && !WorldBattleThreat.shouldAttack(unit, target)) continue
            if (origin.aerialDistanceTo(target) == 1) continue
            val positions = target.neighbors.filter { civ.hasExplored(it) }
                .sortedWith(compareBy<TileInfo> { origin.aerialDistanceTo(it) }.thenBy { it.position.x }.thenBy { it.position.y })
            for (tile in positions) if (approach(tile, "advance")) return true
        }
        return false
    }
}
