package com.unciv.testing.characterization.scenario

import com.badlogic.gdx.math.Vector2
import com.unciv.logic.civilization.PlayerType
import com.unciv.testing.city.CityTestFixture
import org.junit.Assert.*
import org.junit.Test

/** Проверяет игровые операции движения, которые вызывают экран карты и автоматизация. */
class WorldMovementTest {
    /** Сравниваем значения, поскольку клетки и герои принадлежат разным мирам. */
    private data class Arrival(val position: Vector2, val remaining: Float, val visible: Set<Vector2>)

    private fun moveTowardsDistantTile(automated: Boolean): Arrival = CityTestFixture().use { fixture ->
        val owner = fixture.civilization
        if (automated) owner.playerType = PlayerType.AI
        val hero = owner.placeUnitNearTile(Vector2.Zero, "Warrior")!!
        val origin = hero.currentTile
        val target = fixture.game.tileMap[Vector2(5f, 0f)]
        hero.currentMovement = 2f
        hero.updateVisibleTiles()
        val initialView = hero.viewableTiles.toSet()
        val reached = if (automated) hero.movement.headTowards(target) else {
            // Два игровых вызова из WorldMapHolder.moveGroup без фонового потока и отрисовки.
            val step = hero.movement.getTileToMoveToThisTurn(target)
            assertSame(origin, hero.currentTile)
            assertEquals(2f, hero.currentMovement, 0f)
            hero.movement.moveToTile(step)
            step
        }
        assertSame(reached, hero.currentTile)
        assertSame(hero, reached.militaryUnit)
        assertNull(origin.militaryUnit)
        assertTrue(reached.aerialDistanceTo(target) in 1 until origin.aerialDistanceTo(target))
        assertTrue(hero.currentMovement in 0f..2f && hero.currentMovement < 2f)
        assertTrue(hero.viewableTiles.any { it !in initialView })
        Arrival(reached.position.cpy(), hero.currentMovement, hero.viewableTiles.map { it.position.cpy() }.toSet())
    }

    /** До дальней цели за ход не дойти. Оба пути должны дать одинаковую остановку, расход и обзор. */
    @Test
    fun calculatedStepAndHeadTowardsAgreeOnPartialRoute() {
        val manual = moveTowardsDistantTile(automated = false)
        val automated = moveTowardsDistantTile(automated = true)
        assertEquals(manual, automated)
    }

    /** Соседняя клетка с союзным воином допускает проход, но не остановку второго воина. */
    @Test
    fun occupiedAdjacentDestinationKeepsBothUnitsInPlace() {
        CityTestFixture().use { fixture ->
            val owner = fixture.civilization
            val hero = owner.placeUnitNearTile(Vector2.Zero, "Warrior")!!
            val origin = hero.currentTile
            val target = fixture.game.tileMap[Vector2(1f, 0f)]
            val guard = owner.placeUnitNearTile(target.position, "Warrior")!!
            assertSame(target, guard.currentTile)
            hero.currentMovement = 2f
            assertTrue(hero.movement.canPassThrough(target))
            assertFalse(hero.movement.canMoveTo(target))
            assertSame(origin, hero.movement.getTileToMoveToThisTurn(target))
            assertSame(origin, hero.movement.headTowards(target))
            assertSame(hero, origin.militaryUnit)
            assertSame(guard, target.militaryUnit)
            assertEquals(2f, hero.currentMovement, 0f)
            assertEquals(2, owner.getCivUnits().count())
        }
    }

    /** При отсутствии выхода расчёт сообщает об ошибке до перемещения и списания очков. */
    @Test
    fun enclosedHeroCannotStartRoute() {
        CityTestFixture().use { fixture ->
            val hero = fixture.civilization.placeUnitNearTile(Vector2.Zero, "Warrior")!!
            val origin = hero.currentTile
            val target = fixture.game.tileMap[Vector2(4f, 0f)]
            val ring = origin.neighbors.toList()
            assertEquals(6, ring.size)
            for (tile in ring) {
                tile.baseTerrain = "Mountain"
                tile.setTransients()
                assertFalse(hero.movement.canPassThrough(tile))
            }
            hero.currentMovement = 2f
            hero.updateVisibleTiles()
            val visible = hero.viewableTiles.toSet()
            assertFalse(hero.movement.canReach(target))
            // Исключение объявлено внутри getTileToMoveToThisTurn и недоступно по типу снаружи.
            val failure = runCatching { hero.movement.headTowards(target) }.exceptionOrNull()
            assertEquals("UnreachableDestinationException", failure?.javaClass?.simpleName)
            assertSame(origin, hero.currentTile)
            assertSame(hero, origin.militaryUnit)
            assertNull(target.militaryUnit)
            assertEquals(2f, hero.currentMovement, 0f)
            assertEquals(visible, hero.viewableTiles.toSet())
            assertTrue(ring.all { it.baseTerrain == "Mountain" && it.militaryUnit == null })
        }
    }
}
