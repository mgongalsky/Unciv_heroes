package com.unciv.testing.characterization.scenario

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.backends.headless.mock.input.MockInput
import com.badlogic.gdx.math.Vector2
import com.unciv.logic.map.MapUnit
import com.unciv.logic.map.TileInfo
import com.unciv.logic.map.Visitable
import com.unciv.testing.city.CityTestFixture
import org.junit.Assert.*
import org.junit.Test

/** Запускает настоящий путь посещения без экрана и восстанавливает ввод даже при ошибке фикстуры. */
internal fun withResourceMap(check: (CityTestFixture, MapUnit) -> Unit) {
    val previousInput = Gdx.input
    try {
        Gdx.input = MockInput()
        CityTestFixture().use { fixture ->
            val hero = requireNotNull(fixture.civilization.placeUnitNearTile(Vector2.Zero, "Warrior"))
            hero.currentMovement = 10f
            check(fixture, hero)
        }
    } finally {
        Gdx.input = previousInput
    }
}

/** После назначения объекта восстанавливает его тип посещения, как при подготовке клетки карты. */
internal fun TileInfo.placeResource(name: String): Visitable {
    changeImprovement(name)
    val resource = Visitable(name, this)
    resource.setVisitability()
    visitable = resource
    return resource
}

/** Характеризует существующую выдачу добычи через отложенный обработчик клетки. */
class ResourceCollectionTest {
    /** Повторное посещение до завершения сохраняет первый обработчик и одну награду. */
    @Test
    fun goldWaitsForCompletionAndRejectsASecondStart() {
        withResourceMap { fixture, hero ->
            val civ = fixture.civilization
            val tile = hero.currentTile
            val resource = tile.placeResource("Gold")
            civ.lastSeenImprovement[tile.position] = "Gold"
            val gold = civ.gold
            val messages = civ.capturedNotifications.size

            assertTrue(resource.visit(hero))
            val complete = requireNotNull(tile.collectionCallback)
            assertTrue(tile.isItemBeingCollected)
            assertFalse(tile.improvementAnimationStarted)
            assertFalse(resource.visit(hero))
            assertSame(complete, tile.collectionCallback)
            assertEquals(gold, civ.gold)
            assertEquals(messages, civ.capturedNotifications.size)
            assertEquals("Gold", tile.improvement)
            assertSame(resource, tile.visitable)

            tile.improvementAnimationStarted = true
            complete()
            assertEquals(gold + 5, civ.gold)
            assertEquals(listOf("We have received [5] Gold"), civ.capturedNotifications.drop(messages))
            assertNull(tile.improvement)
            assertNull(tile.visitable)
            assertNull(civ.lastSeenImprovement[tile.position])
            assertFalse(tile.isItemBeingCollected)
            assertFalse(tile.improvementAnimationStarted)
            assertNull(tile.collectionCallback)

            hero.visitPlace(tile)
            assertEquals(gold + 5, civ.gold)
            assertEquals(messages + 1, civ.capturedNotifications.size)
        }
    }

    /** Еда увеличивает запасы единственного города и одновременно пополняет казну. */
    @Test
    fun foodAddsTwentyFoodAndTwentyGold() {
        withResourceMap { fixture, hero ->
            val city = fixture.foundCity(Vector2(3f, 0f))
            val food = city.population.foodStored
            val gold = fixture.civilization.gold
            val tile = hero.currentTile
            assertTrue(tile.placeResource("Food").visit(hero))
            assertEquals(food, city.population.foodStored)
            assertEquals(gold, fixture.civilization.gold)
            requireNotNull(tile.collectionCallback).invoke()
            assertEquals(food + 20, city.population.foodStored)
            assertEquals(gold + 20, fixture.civilization.gold)
            assertNull(tile.improvement)
        }
    }

    /** Производство зачисляется в текущий проект города при завершении подбора. */
    @Test
    fun productionAddsFortyToTheActiveConstruction() {
        withResourceMap { fixture, hero ->
            val constructions = fixture.foundCity(Vector2(3f, 0f)).cityConstructions
            constructions.currentConstructionFromQueue = "Warrior"
            val work = constructions.getWorkDone("Warrior")
            val tile = hero.currentTile
            assertTrue(tile.placeResource("Production").visit(hero))
            assertEquals(work, constructions.getWorkDone("Warrior"))
            requireNotNull(tile.collectionCallback).invoke()
            assertEquals(work + 40, constructions.getWorkDone("Warrior"))
            assertNull(tile.improvement)
        }
    }

    /** Без города оба городских ресурса исчезают без начисления золота и без сообщения о награде. */
    @Test
    fun foodAndProductionDisappearWithoutRewardWhenThereIsNoCity() {
        withResourceMap { fixture, hero ->
            val civ = fixture.civilization
            assertTrue(civ.cities.isEmpty())
            val gold = civ.gold
            val messages = civ.capturedNotifications.toList()
            val tile = hero.currentTile
            for (name in listOf("Food", "Production")) {
                assertTrue(name, tile.placeResource(name).visit(hero))
                requireNotNull(tile.collectionCallback).invoke()
                assertNull(name, tile.improvement)
                assertNull(name, tile.visitable)
                assertFalse(name, tile.isItemBeingCollected)
                assertEquals(name, gold, civ.gold)
                assertEquals(name, messages, civ.capturedNotifications)
            }
        }
    }

    /** Фиксирует расхождение между начислением науки и числом в уведомлении старой реализации. */
    @Test
    fun scienceAddsThirtyToResearchButReportsTwenty() {
        withResourceMap { fixture, hero ->
            val civ = fixture.civilization
            val tech = civ.tech
            val technology = fixture.ruleset.technologies.values.first {
                it.name !in tech.techsResearched && it.cost > 100
            }.name
            tech.techsToResearch.clear()
            tech.techsToResearch.add(technology)
            val before = tech.researchOfTech(technology)
            val tile = hero.currentTile
            assertTrue(tile.placeResource("Science").visit(hero))
            assertEquals(before, tech.researchOfTech(technology))
            requireNotNull(tile.collectionCallback).invoke()
            assertEquals(before + 30, tech.researchOfTech(technology))
            assertEquals("We have received [20] science points", civ.capturedNotifications.last())
            assertNull(tile.improvement)
        }
    }

    /** При пустой очереди исследований сообщение о науке всё равно создаётся. */
    @Test
    fun scienceStillReportsTwentyWithoutActiveResearch() {
        withResourceMap { fixture, hero ->
            val civ = fixture.civilization
            civ.tech.techsToResearch.clear()
            val messages = civ.capturedNotifications.size
            val tile = hero.currentTile
            assertTrue(tile.placeResource("Science").visit(hero))
            requireNotNull(tile.collectionCallback).invoke()
            assertTrue(civ.tech.techsToResearch.isEmpty())
            assertEquals(listOf("We have received [20] science points"), civ.capturedNotifications.drop(messages))
            assertNull(tile.improvement)
        }
    }

    /** Объект Happiness удаляется без изменения счастья и без уведомления. */
    @Test
    fun happinessIsRemovedWithoutChangingHappinessOrNotifying() {
        withResourceMap { fixture, hero ->
            val civ = fixture.civilization
            val happiness = civ.getHappiness()
            val messages = civ.capturedNotifications.toList()
            val tile = hero.currentTile
            assertTrue(tile.placeResource("Happiness").visit(hero))
            requireNotNull(tile.collectionCallback).invoke()
            assertEquals(happiness, civ.getHappiness())
            assertEquals(messages, civ.capturedNotifications)
            assertNull(tile.improvement)
            assertNull(tile.collectionCallback)
        }
    }
}
