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
}
