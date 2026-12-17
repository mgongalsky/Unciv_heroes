package com.unciv.logic.map

import com.unciv.logic.civilization.NotificationIcon
import com.unciv.models.stats.Stat
import com.unciv.pure.application.visitable.CollectPickupUseCase
import com.unciv.pure.domain.visitable.PickupKind
import kotlin.random.Random

/** Применяет решение чистой операции к текущему миру и публикует событие после очистки клетки. */
internal object PickupAdapter {
    fun collect(place: Visitable, hero: MapUnit): Boolean {
        val tile = place.parentTile
        val civ = hero.civInfo
        val cities = civ.cities
        val input = CollectPickupUseCase.Input(
            expected = place.improvement,
            actual = tile.improvement,
            sameObject = tile.visitable === place,
            heroAlive = !hero.isDestroyed,
            heroOnTile = !hero.isDestroyed && hero.currentTile === tile,
            cityCount = cities.size,
            hasResearch = civ.tech.currentTechnologyName() != null,
            x = tile.position.x,
            y = tile.position.y,
            guarded = guards(tile, hero).any()
        )
        // Сохраняем прежний seed и порядок городов при выборе через Collection.random.
        val result = CollectPickupUseCase.execute(input) { count ->
            Random(tile.position.toString().hashCode()).nextInt(count)
        } ?: return false
        val city = result.cityIndex?.let { cities.elementAt(it) }
        val reward = result.reward
        if (reward.food > 0) requireNotNull(city).population.addFoodPoints(reward.food)
        if (reward.production > 0) requireNotNull(city).cityConstructions.addProductionPoints(reward.production)
        if (reward.gold > 0) civ.addGold(reward.gold)
        if (reward.science > 0) civ.addStat(Stat.Science, reward.science)
        tile.removeImprovement()
        civ.lastSeenImprovement.remove(tile.position)
        when (result.event.kind) {
            PickupKind.Gold -> civ.addNotification(
                "We have received [${reward.gold}] Gold",
                NotificationIcon.Gold
            )

            PickupKind.Food -> if (city != null) civ.addNotification(
                "[Your city ${city.name}] has extra food!", city.location, NotificationIcon.Food
            )

            PickupKind.Production -> if (city != null) civ.addNotification(
                "[Your city ${city.name}] has extra production!",
                city.location,
                NotificationIcon.Production
            )
            // В M1-A зафиксирован именно этот текст, в том числе при пустой очереди исследований.
            PickupKind.Science -> civ.addNotification(
                "We have received [20] science points",
                NotificationIcon.Science
            )

            PickupKind.Happiness -> Unit
        }
        civ.gameInfo.onPickupCollected?.invoke(result.event)
        return true
    }

    /** Обычные герои тоже получают isMonster в BaseUnit.getMapUnit. Только у группы монстров задано исходное количество. */
    fun guards(tile: TileInfo, hero: MapUnit): Sequence<MapUnit> = tile.neighbors
        .mapNotNull { it.militaryUnit }
        .filter { guard ->
            guard.isMonster && guard.amount > 0 && !guard.isDestroyed && guard.civInfo !== hero.civInfo &&
                    guard.army.getAllTroops().any { it != null && it.currentAmount > 0 }
        }
}
