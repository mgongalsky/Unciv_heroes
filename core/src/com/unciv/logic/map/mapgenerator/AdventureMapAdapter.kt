package com.unciv.logic.map.mapgenerator

import com.unciv.logic.GameInfo
import com.unciv.logic.map.MapUnit
import com.unciv.logic.map.RoadStatus
import com.unciv.logic.map.TileInfo
import com.unciv.pure.application.army.FillArmyUseCase
import com.unciv.pure.application.mapgeneration.PlanAdventureMap
import com.unciv.pure.domain.city.CityFoundingRules
import com.unciv.pure.domain.mapgeneration.AdventureRewards
import com.unciv.pure.domain.troop.RulesetTroopDefinitionSource

/** Переносит план приключений на новую случайную карту после размещения стартовых армий. */
internal object AdventureMapAdapter {
    fun populate(game: GameInfo) {
        val map = game.tileMap
        val rules = game.ruleSet
        val village = CityFoundingRules.VILLAGE
        if (map.mapParameters.name.isNotEmpty() || village !in rules.tileImprovements) return
        val tiles = map.values.filter { it.isLand && !it.isImpassible() }
            .sortedWith(compareBy<TileInfo> { it.position.x }.thenBy { it.position.y })
        val indices = tiles.withIndex().associate { it.value to it.index }
        val starts = game.civilizations.filter { !it.isBarbarian() && !it.isSpectator() }
            .mapNotNull { civ ->
                val units = civ.getCivUnits().sortedBy { it.id }.toList()
                units.firstOrNull { it.currentTile.improvement == village }?.currentTile
                    ?: units.firstOrNull()?.currentTile
            }.toSet()
        val cells = tiles.map { tile ->
            PlanAdventureMap.Cell(
                neighbors = tile.neighbors.mapNotNull { indices[it] }.toList(),
                cost = if (tile.isRoughTerrain()) 3 else 2,
                available = tile.improvement == null && tile.resource == null && !tile.isNaturalWonder() &&
                    tile.getFirstUnit() == null && !tile.isCityCenter(),
                start = tile in starts, village = tile.improvement == village,
                settleable = tile.canBeSettled()
            )
        }
        val barbarians = game.civilizations.firstOrNull { it.isBarbarian() }
        val peasant = rules.units["Peasant"]
        val plan = PlanAdventureMap.generate(
            cells, map.mapParameters.seed, AdventureRewards.available(rules.tileImprovements.keys),
            allowGuards = !game.gameParameters.noBarbarians && barbarians != null &&
                peasant != null && peasant.isLandUnit() && !peasant.isCivilian(),
            allowVillages = !map.mapParameters.noRuins
        )
        // Готовим все отряды на копии счётчиков. Номера войск принадлежат этой партии.
        val ids = game.sessionIds.copy()
        val source = RulesetTroopDefinitionSource(rules)
        val monsters = plan.guards.map { guard ->
            val tile = tiles[guard.cell]
            val monster = MapUnit(isMonster = true, deferArmy = true)
            monster.name = "Peasant"
            monster.amount = guard.amount
            monster.id = ids.nextUnit()
            monster.currentTile = tile
            monster.originalOwner = requireNotNull(barbarians).civName
            FillArmyUseCase.execute(monster.army, monster.name, monster.amount, source, ids)
            monster
        }
        // Нейтральная дорога не получает плательщика до перехода клетки во владение города.
        if (RoadStatus.Road.improvement(rules) != null) for (index in plan.roads) {
            val tile = tiles[index]
            if (tile.roadStatus == RoadStatus.None) tile.roadStatus = RoadStatus.Road
        }
        for (index in plan.newVillages) tiles[index].changeImprovement(village)
        fun place(index: Int, name: String) {
            val tile = tiles[index]
            tile.changeImprovement(name)
            // Само изменение имени не создаёт Visitable, его восстанавливает подготовка клетки.
            tile.setTerrainTransients()
        }
        for ((index, kind) in plan.freeRewards) place(index, kind.name)
        for (guard in plan.guards) for ((index, kind) in guard.rewards) place(index, kind.name)
        game.sessionIds.reserveUnit(ids.lastUnit)
        game.sessionIds.reserveTroop(ids.lastTroop)
        for (monster in monsters) {
            monster.assignOwner(requireNotNull(barbarians), false)
            monster.currentTile.militaryUnit = monster
            monster.setTransients(rules)
            monster.addMovementMemory()
        }
        // Стартовые отряды уже видят соседние клетки. Обновляем память после размещения находок.
        for (civ in game.civilizations) if (!civ.isSpectator()) civ.updateSightAndResources()
    }
}
