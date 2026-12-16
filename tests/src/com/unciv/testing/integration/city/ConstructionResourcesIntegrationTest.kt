package com.unciv.testing.integration.city

import com.badlogic.gdx.math.Vector2
import com.unciv.json.json
import com.unciv.logic.GameInfo
import com.unciv.logic.civilization.CivilizationInfo
import com.unciv.pure.domain.city.ConstructionResources
import com.unciv.testing.city.CityTestFixture
import org.junit.Assert.*
import org.junit.Test

/** Проверяет начисление на реальной карте, копирование мира и формат сохранения. */
class ConstructionResourcesIntegrationTest {
    private val oneStone = ConstructionResources(stone = 1)

    /** Размещает открытый камень с каменоломней и назначает одного жителя. */
    private fun CityTestFixture.assignStone(): Vector2 {
        val city = foundCity()
        val tile = game.tileMap[Vector2(1f, 0f)]
        assertSame(civilization, tile.getOwner())
        tile.setTileResource(ruleset.tileResources.getValue("Stone"), majorDeposit = true)
        tile.changeImprovement("Quarry")
        civilization.tech.techsResearched.add("Mining")
        city.workedTiles = hashSetOf(tile.position)
        return tile.position
    }

    /** Прогноз не начисляет доход, а после снятия жителя сохраняется накопленный остаток. */
    @Test
    fun endTurnCreditsOnlyWorkedTiles() {
        CityTestFixture().use { fixture ->
            fixture.assignStone()
            val civ = fixture.civilization
            repeat(2) { assertEquals(oneStone, civ.constructionIncome()) }
            assertEquals(ConstructionResources(), civ.constructionResources)
            civ.endTurn()
            assertEquals(oneStone, civ.constructionResources)
            civ.cities.single().workedTiles.clear()
            assertEquals(ConstructionResources(), civ.constructionIncome())
            civ.endTurn()
            assertEquals(oneStone, civ.constructionResources)
        }
    }

    /** Назначение на скрытую или утраченную клетку само по себе ничего не даёт. */
    @Test
    fun requiresDiscoveryAndCurrentOwner() {
        CityTestFixture().use { fixture ->
            val position = fixture.assignStone()
            val civ = fixture.civilization
            civ.tech.techsResearched.remove("Mining")
            assertEquals(ConstructionResources(), civ.constructionIncome())
            civ.tech.techsResearched.add("Mining")
            assertEquals(oneStone, civ.constructionIncome())
            fixture.game.tileMap[position].setOwningCity(null)
            assertEquals(ConstructionResources(), civ.constructionIncome())
        }
    }

    /** Два города одной цивилизации получают доход с общей клетки только один раз. */
    @Test
    fun countsSharedAssignmentOnce() {
        CityTestFixture().use { fixture ->
            val position = fixture.assignStone()
            val first = fixture.civilization.cities.single()
            val second = fixture.foundCity(Vector2(4f, 0f))
            second.workedTiles = hashSetOf(position)
            first.workedTiles = hashSetOf(position)
            assertEquals(oneStone, fixture.civilization.constructionIncome())
            first.workedTiles.clear()
            assertEquals(oneStone, fixture.civilization.constructionIncome())
        }
    }

    /** Оплата на копии партии не меняет оригинал, отказ сохраняет весь баланс. */
    @Test
    fun spendingOnCloneIsIsolated() {
        CityTestFixture().use { fixture ->
            fixture.assignStone()
            fixture.civilization.endTurn()
            val copy = fixture.game.clone().getCivilization("Rome")
            assertFalse(copy.trySpendConstructionResources(ConstructionResources(stone = 1, clay = 1)))
            assertEquals(oneStone, copy.constructionResources)
            assertTrue(copy.trySpendConstructionResources(oneStone))
            assertEquals(ConstructionResources(), copy.constructionResources)
            assertEquals(oneStone, fixture.civilization.constructionResources)
        }
    }

    /** Полная партия восстанавливает запас, после загрузки доступна оплата. */
    @Test
    fun savedWorldRetainsSpendableStock() {
        CityTestFixture().use { fixture ->
            fixture.assignStone()
            fixture.civilization.endTurn()
            val saved = json().toJson(fixture.game)
            val loaded = json().fromJson(GameInfo::class.java, saved).getCivilization("Rome")
            assertEquals(oneStone, loaded.constructionResources)
            assertTrue(loaded.trySpendConstructionResources(oneStone))
            assertEquals(ConstructionResources(), loaded.constructionResources)
        }
    }

    /** Старый контейнер цивилизации без поля материалов начинает с нулевого запаса. */
    @Test
    fun missingStockDefaultsToZero() {
        val loaded = json().fromJson(CivilizationInfo::class.java, "{\"civName\":\"Rome\",\"cities\":[]}")
        assertEquals(ConstructionResources(), loaded.constructionResources)
        assertFalse(loaded.trySpendConstructionResources(oneStone))
    }

    /** Для каждого материала проверяет отсутствие, чужой тип и правильный тип улучшения на одной и той же позиции в независимых мирах. */
    @Test
    fun onlyMatchingImprovementsProduceMaterials() {
        val cases = listOf(
            Triple("Stone", "Quarry", oneStone),
            Triple("Lumber", "Lumber mill", ConstructionResources(lumber = 1)),
            Triple("Clay", "Clay pit", ConstructionResources(clay = 1))
        )
        for ((index, case) in cases.withIndex()) {
            val (resource, improvement, expected) = case
            CityTestFixture().use { fixture ->
                val city = fixture.foundCity()
                val civ = fixture.civilization
                val tile = fixture.game.tileMap[Vector2(1f, 0f)]
                assertSame(resource, civ, tile.getOwner())
                civ.tech.techsResearched.addAll(listOf("Mining", "Woodcraft", "Pottery"))
                tile.setTileResource(
                    fixture.ruleset.tileResources.getValue(resource),
                    majorDeposit = true
                )
                city.workedTiles = hashSetOf(tile.position)
                assertNull(resource, tile.getUnpillagedImprovement())
                assertEquals(resource, ConstructionResources(), civ.constructionIncome())
                tile.changeImprovement(cases[(index + 1) % cases.size].second)
                assertEquals(resource, ConstructionResources(), civ.constructionIncome())
                tile.changeImprovement(improvement)
                assertEquals(resource, expected, civ.constructionIncome())
            }
        }
    }

    /** Отсутствие и разграбление каменоломни останавливают начисление, ремонт возобновляет добычу. */
    @Test
    fun quarryMustBeOperationalAtEndTurn() {
        CityTestFixture().use { fixture ->
            val position = fixture.assignStone()
            val tile = fixture.game.tileMap[position]
            val civ = fixture.civilization
            val city = civ.cities.single()
            fun finishWithWorker(expected: Int) {
                city.workedTiles = hashSetOf(position)
                civ.endTurn()
                assertEquals(expected, civ.constructionResources.stone)
            }
            tile.changeImprovement(null)
            finishWithWorker(0)
            tile.changeImprovement("Quarry")
            finishWithWorker(1)
            tile.setPillaged()
            assertNull(tile.getUnpillagedImprovement())
            finishWithWorker(1)
            tile.setRepaired()
            finishWithWorker(2)
        }
    }
}
