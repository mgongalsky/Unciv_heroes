package com.unciv.logic.automation

import com.unciv.logic.WorldCommandAdapter
import com.unciv.logic.army.ArmyManager
import com.unciv.logic.city.CityFounding
import com.unciv.logic.civilization.CivilizationInfo
import com.unciv.logic.civilization.diplomacy.DiplomacyFlags
import com.unciv.logic.map.MapUnit
import com.unciv.logic.map.TileInfo
import com.unciv.models.ruleset.unique.UniqueType
import com.unciv.pure.application.TransferFoodUseCase
import com.unciv.pure.application.ai.PlanAiTurn
import com.unciv.pure.application.ai.PlanAiTurn.Goal
import com.unciv.pure.application.ai.PlanAiTurn.Task
import com.unciv.pure.domain.ai.ArmyBudget

/** Профиль и назначения действуют один ход и не переносят клетки между мирами. */
class StrategicAiAdapter(private val civ: CivilizationInfo) {
    private val game = civ.gameInfo
    private val style = AiStrategy.styleFor(civ)
    private val reserved = hashSetOf<TileInfo>()

    /** Сохраняем последнюю армию и даём основателю завершить ближайшее расширение. */
    fun act(unit: MapUnit): Boolean {
        if (style == null || unit.civInfo !== civ || unit.isDestroyed || unit.currentMovement <= 0f ||
                unit.isCivilian() || unit.isTransported || !unit.baseUnit.isLandUnit() || unit.health < 50 ||
                unit.army.getAllTroops().none { it != null && it.currentAmount > 0 }
        ) return false
        val origin = unit.currentTile
        val armies = civ.getCivUnits()
            .count { !it.isDestroyed && it.isMilitary() && it.baseUnit.isLandUnit() }
        val canFound = unit.hasUnique(UniqueType.FoundCity) && (civ.cities.isEmpty() || armies > 1)
        fun available(tile: TileInfo) = tile !in reserved && civ.hasExplored(tile) && tile.isLand &&
                !tile.isImpassible() && (tile === origin || (unit.movement.canMoveTo(tile) && unit.getDamageFromTerrain(
            tile
        ) <= 0))

        fun pursue(tile: TileInfo, task: Task): Boolean {
            if (tile !== origin) {
                if (!unit.movement.canReach(tile)) return false
                unit.movement.headTowards(tile)
                if (unit.isDestroyed) return true
                if (unit.currentTile === origin) return false
                reserved.add(tile)
                game.aiMatchReport?.record(civ.civName, task.name, game.turns)
            }
            if (task == Task.FOUND && unit.currentTile === tile &&
                    allowedVillage(unit, tile) && CityFounding.canFoundHere(unit)
            ) {
                val adapter = WorldCommandAdapter(game)
                adapter.execute(civ.civName, adapter.foundCity(unit))
            }
            return unit.isDestroyed || unit.currentTile !== origin
        }
        // Добыча и возврат за подкреплением не должны бесконечно отвлекать второго основателя.
        if (canFound && civ.cities.size == 1 && origin.neighbors.none { tile ->
                    tile in civ.viewableTiles && tile.militaryUnit?.let { civ.isAtWarWith(it.civInfo) } == true
                }) {
            val nearby = origin.getTilesInDistance(5).filter { tile ->
                civ.hasExplored(tile) && tile.roadStatus != com.unciv.logic.map.RoadStatus.None &&
                        allowedVillage(unit, tile) && available(tile)
            }
                .sortedWith(compareBy<TileInfo> { origin.aerialDistanceTo(it) }.thenBy { it.position.x }
                    .thenBy { it.position.y })
            for (tile in nearby) if (pursue(tile, Task.FOUND)) return true
        }
        if (AiCampaign.advance(unit, reserved)) return true
        val goals = AdventureAiAdapter.goals(unit, reserved).toMutableList()
        for (tile in game.tileMap.values) {
            if (!available(tile)) continue
            val x = tile.position.x.toInt()
            val y = tile.position.y.toInt()
            val distance = origin.aerialDistanceTo(tile)
            if (canFound && allowedVillage(unit, tile)) {
                goals.add(Goal(Task.FOUND, x, y, distance))
            } else if (tile !== origin) {
                if (tile in civ.viewableTiles && tile.visitable?.visitability == com.unciv.logic.map.Visitability.takeable) continue
                val unseen = tile.neighbors.count { !civ.hasExplored(it) }
                if (unseen > 0) goals.add(Goal(Task.EXPLORE, x, y, distance, unseen))
            }
        }
        for (goal in PlanAiTurn.rank(style, civ.cities.size, armies, goals)) {
            val tile = game.tileMap[goal.x, goal.y]
            if (goal.task == Task.COLLECT || goal.task == Task.CLEAR_GUARD) {
                if (!AdventureAiAdapter.act(unit, goal.task, tile)) continue
                reserved.add(tile)
                game.aiMatchReport?.record(civ.civName, goal.task.name, game.turns)
                return true
            }
            if (pursue(tile, goal.task)) return true
        }
        game.aiMatchReport?.record(civ.civName, "noReachableGoal", game.turns)
        return false
    }

    /** Не нарушаем обещание не селиться у известных городов другого владельца. */
    private fun allowedVillage(unit: MapUnit, tile: TileInfo): Boolean {
        if (!CityFounding.isAvailable(unit, tile) || tile.isCityCenter() || !tile.canBeSettled()) return false
        val owner = tile.getOwner()
        if (owner != null && owner !== civ) return false
        return civ.getKnownCivs().none { other ->
            other !== civ && other.getDiplomacyManager(civ).hasFlag(DiplomacyFlags.AgreedToNotSettleNearUs) &&
                other.cities.any { civ.hasExplored(it.location) && it.getCenterTile().aerialDistanceTo(tile) <= 6 }
        }
    }

    /** Пополнение доступно только владельцу в центре своего города. Полный перенос сохраняет состояние отряда. */
    private fun replenish(unit: MapUnit) {
        val tile = unit.currentTile
        if (!tile.isCityCenter() || tile.militaryUnit !== unit) return
        val city = tile.getCity() ?: return
        if (city.ownerOrNull !== civ) return
        val source = city.garrisonInfo
        val target = unit.army
        val empty = target.getAllTroops().indexOfFirst { it == null }
        if (empty >= 0 && source !== target) {
            val index = ArmyBudget.reinforcement(source.getAllTroops().map { it?.currentAmount ?: 0 })
            if (index != null && ArmyManager(source, target)
                    .swapOrCombineTroops(source, index, target, empty, combine = false)) {
                game.aiMatchReport?.record(civ.civName, "reinforced", game.turns)
            }
        }
        if (unit.isMonster) return
        val amount = ArmyBudget.provisions(city.population.foodStored, unit.hero.currentFood, unit.hero.baseFoodCapacity.toFloat())
        if (amount > 0) {
            TransferFoodUseCase.execute(unit.hero, city, amount.toFloat())
            game.aiMatchReport?.record(civ.civName, "resupplied", game.turns)
        }
    }

    /** Выполняем снабжение до выхода армий из городов. */
    fun prepareArmies() {
        if (style == null) return
        for (unit in civ.getCivUnits()) {
            if (!unit.isDestroyed && unit.isMilitary() && !unit.isTransported) replenish(unit)
        }
    }
}
