package com.unciv.testing.characterization.scenario

import com.badlogic.gdx.math.Vector2
import com.unciv.logic.map.Visitability
import org.junit.Assert.*
import org.junit.Test

/** Проверяет подготовку объектов карты и подбор без экрана и ручного завершения анимации. */
class ResourcePickupRegressionTest {
    /** Клетка с одним названием улучшения должна распознать добычу при первой подготовке карты. */
    @Test
    fun terrainSetupRecognizesEachPickupWithoutSavedVisitData() {
        withResourceMap { fixture, _ ->
            val names = listOf("Gold", "Science", "Production", "Food", "Happiness")
            val types = names.mapIndexed { index, name ->
                val tile = fixture.game.tileMap[Vector2(index + 1f, 0f)]
                tile.improvement = name
                tile.visitable = null
                tile.setTerrainTransients()
                tile.visitable?.visitability
            }
            assertEquals(names.map { Visitability.takeable }, types)
        }
    }

    /** Даже заведомо распознанное золото должно выдаваться при движении без графического окна. */
    @Test
    fun recognizedGoldIsCollectedOnceWithoutRendering() {
        withResourceMap { fixture, hero ->
            val origin = hero.currentTile
            val target = fixture.game.tileMap[Vector2(1f, 0f)]
            target.placeResource("Gold")
            assertEquals(Visitability.takeable, target.visitable?.visitability)
            val gold = fixture.civilization.gold

            hero.movement.moveToTile(target)

            assertEquals(gold + 5, fixture.civilization.gold)
            assertSame(target, hero.currentTile)
            assertNull(target.improvement)
            assertNull(target.visitable)
            hero.movement.moveToTile(origin)
            assertSame(origin, hero.currentTile)
            hero.movement.moveToTile(target)
            assertSame(target, hero.currentTile)
            assertEquals(gold + 5, fixture.civilization.gold)
        }
    }

    /** Даже прямое посещение не обходит живую охрану. После её снятия доступно одно начисление. */
    @Test
    fun guardedGoldSurvivesVisitUntilGuardIsRemoved() {
        withResourceMap { fixture, hero ->
            val target = hero.currentTile
            val place = target.placeResource("Gold")
            val adjacent = target.neighbors.first { it.getFirstUnit() == null }
            val monster = com.unciv.logic.map.MapUnit(5, "Peasant", adjacent)
            adjacent.militaryUnit = monster
            monster.refreshProtectedTiles()
            val gold = fixture.civilization.gold
            var events = 0
            fixture.game.observePickups { events++ }.use {
                assertFalse(place.visit(hero))
                assertSame(place, target.visitable)
                assertEquals("Gold", target.improvement)
                assertEquals(gold, fixture.civilization.gold)
                assertEquals(0, events)
                monster.removeProtectedTiles()
                adjacent.militaryUnit = null
                assertTrue(place.visit(hero))
                assertFalse(place.visit(hero))
                assertNull(target.improvement)
                assertEquals(gold + 5, fixture.civilization.gold)
                assertEquals(1, events)
            }
        }
    }

    /** Соседний герой другой стороны без группы монстров не закрывает одноразовую находку. */
    @Test
    fun ordinaryForeignHeroDoesNotGuardGold() {
        withResourceMap { fixture, hero ->
            val target = hero.currentTile
            val place = target.placeResource("Gold")
            val adjacent = target.neighbors.first { it.getFirstUnit() == null }
            val other = com.unciv.testing.integration.support.FakeCivilizationInfo().apply {
                civName = "Greece"
                gameInfo = fixture.game
                nation = fixture.ruleset.nations.getValue(civName)
            }
            fixture.game.civilizations.add(other)
            other.setTransients()
            val neighbor = fixture.ruleset.units.getValue("Warrior").getMapUnit(other)
            neighbor.currentTile = adjacent
            neighbor.assignOwner(other, false)
            adjacent.militaryUnit = neighbor
            neighbor.refreshProtectedTiles()
            assertEquals(0, neighbor.amount)
            assertTrue(neighbor.army.getAllTroops().any { it != null && it.currentAmount > 0 })
            val gold = fixture.civilization.gold
            assertTrue(place.visit(hero))
            assertEquals(gold + 5, fixture.civilization.gold)
        }
    }
}
