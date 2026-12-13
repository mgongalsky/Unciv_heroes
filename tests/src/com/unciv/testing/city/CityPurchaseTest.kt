package com.unciv.testing.city

import com.unciv.logic.city.CityInfo
import com.unciv.models.ruleset.Building
import com.unciv.models.stats.Stat
import org.junit.Assert.*
import org.junit.Test

/** Проверяет покупку на настоящем городе и наборе правил без графического интерфейса. */
class CityPurchaseTest {
    /** Амбар доступен после изучения гончарного дела и не требует запаса стратегических ресурсов. */
    private fun prepareGranary(fixture: CityTestFixture): Pair<CityInfo, Building> {
        val building = fixture.ruleset.buildings.getValue("Granary")
        fixture.civilization.tech.techsResearched.add("Pottery")
        val city = fixture.foundCity()
        assertFalse(building.name in city.cityConstructions.builtBuildings)
        assertTrue(building.canBePurchasedWithStat(city, Stat.Gold))
        assertTrue(
            "Причины отказа для амбара ${building.getRejectionReasons(city.cityConstructions)}",
            building.isPurchasable(city.cityConstructions)
        )
        assertTrue(requireNotNull(building.getStatBuyCost(city, Stat.Gold)) > 0)
        return city to building
    }

    /** Недоступная валюта, недостаток золота и устаревшая очередь не создают здание. */
    @Test fun rejectedPurchaseLeavesCityAndReserveUnchanged() {
        CityTestFixture().use { fixture ->
            val (city, building) = prepareGranary(fixture)
            val production = city.cityConstructions
            val price = requireNotNull(building.getStatBuyCost(city, Stat.Gold))
            production.currentConstructionFromQueue = "Nothing"
            val queue = production.constructionQueue.toList()
            val buildings = production.builtBuildings.toSet()
            val gold = fixture.civilization.gold
            assertTrue(gold < price)
            assertFalse(production.purchaseConstruction(building.name, -1, false))
            assertEquals(gold, fixture.civilization.gold)
            city.addStat(Stat.Gold, price + 100)
            val funded = fixture.civilization.gold
            assertTrue(funded >= price)
            assertFalse(production.purchaseConstruction(building.name, -1, false, Stat.Production))
            assertFalse(production.purchaseConstruction(building.name, 0, false))
            assertFalse(production.purchaseConstruction(building.name, -2, false))
            assertFalse(production.purchaseConstruction(building.name, -1, false, expectedCost = price + 1))
            assertFalse(production.purchaseConstruction("missing construction", -1, false))
            assertEquals(funded, fixture.civilization.gold)
            assertEquals(queue, production.constructionQueue)
            assertEquals(buildings, production.builtBuildings)
        }
    }

    /** Покупка списывает показанную цену один раз и удаляет купленное здание из очереди. */
    @Test fun purchaseChargesQuotedCostOnce() {
        CityTestFixture().use { fixture ->
            val (city, building) = prepareGranary(fixture)
            val production = city.cityConstructions
            production.currentConstructionFromQueue = building.name
            val price = requireNotNull(building.getStatBuyCost(city, Stat.Gold))
            city.addStat(Stat.Gold, price + 100)
            val gold = fixture.civilization.gold
            assertTrue(gold >= price)
            assertTrue(production.purchaseConstruction(building.name, 0, false, expectedCost = price))
            assertTrue(building.name in production.builtBuildings)
            assertFalse(building.name in production.constructionQueue)
            assertEquals(gold - price, fixture.civilization.gold)
            assertFalse(production.purchaseConstruction(building.name, 0, false, expectedCost = price))
            assertEquals(gold - price, fixture.civilization.gold)
        }
    }

    /** Команда привязана к городу, владельцу и цене. Повтор принятого запроса не списывает золото. */
    @Test
    fun worldPurchaseRejectsStaleCityAndReplaysOnce() {
        CityTestFixture().use { fixture ->
            val (city, building) = prepareGranary(fixture)
            val adapter = com.unciv.logic.WorldCommandAdapter(fixture.game)
            val price = requireNotNull(building.getStatBuyCost(city, Stat.Gold))
            val command = adapter.purchase(city, building.name, -1, Stat.Gold, price)
            val action = command.action as com.unciv.pure.application.scenario.WorldAction.Purchase
            val owner = fixture.civilization.civName
            val invalid = com.unciv.pure.application.scenario.WorldResult.INVALID
            assertEquals(invalid, adapter.execute(owner, command))
            city.addStat(Stat.Gold, price + 100)
            val before = fixture.civilization.gold
            assertEquals(
                com.unciv.pure.application.scenario.WorldResult.FORBIDDEN,
                adapter.execute("Greece", command)
            )
            for (changed in listOf(
                action.copy(cityId = "replacement"),
                action.copy(acquired = action.acquired + 1),
                action.copy(x = action.x + 1),
                action.copy(cost = price + 1),
                action.copy(tileX = 1),
                action.copy(currency = "unknown"),
                action.copy(queuePosition = -2)
            )) {
                assertEquals(invalid, adapter.execute(owner, command.copy(action = changed)))
            }
            assertEquals(0L, adapter.stamp.revision)
            assertEquals(before, fixture.civilization.gold)
            assertFalse(building.name in city.cityConstructions.builtBuildings)
            repeat(2) {
                assertEquals(
                    com.unciv.pure.application.scenario.WorldResult.APPLIED,
                    adapter.execute(owner, command)
                )
            }
            assertEquals(1L, adapter.stamp.revision)
            assertEquals(before - price, fixture.civilization.gold)
            assertTrue(building.name in city.cityConstructions.builtBuildings)
        }
    }
}
