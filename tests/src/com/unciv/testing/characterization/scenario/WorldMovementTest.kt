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
        // Сравниваем действия в начатом ходу. У нового ИИ до вызова startTurn фаза READY.
        fixture.game.turnPhase = com.unciv.pure.application.scenario.TurnPhase.ACTIVE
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

    /** Повтор принятого шага после копирования и загрузки не выдаёт добычу второй раз. */
    @Test
    fun movementReceiptSurvivesCopyAndReload() {
        withResourceMap { fixture, hero ->
            val game = fixture.game
            val target = game.tileMap[Vector2(1f, 0f)]
            target.placeResource("Gold")
            val before = fixture.civilization.gold
            val adapter = com.unciv.logic.WorldCommandAdapter(game)
            val command = adapter.movement(hero, target)
            val applied = com.unciv.pure.application.scenario.WorldResult.APPLIED
            assertEquals(applied, adapter.execute("Rome", command))
            assertSame(target, hero.currentTile)
            assertEquals(before + 5, fixture.civilization.gold)
            val movement = hero.currentMovement
            val copy = game.clone().apply { setTransients() }
            val data = com.unciv.logic.UncivFiles.gameInfoToString(copy.clone(), true)
            val loaded = com.unciv.logic.UncivFiles.gameInfoFromString(data)
            for (world in listOf(copy, loaded)) {
                val commands = com.unciv.logic.WorldCommandAdapter(world)
                assertEquals(applied, commands.execute("Rome", command))
                assertEquals(1L, commands.stamp.revision)
                val unit = world.currentPlayerCiv.getCivUnits().single { it.id == hero.id }
                assertEquals(movement, unit.currentMovement, 0f)
                assertEquals(before + 5, world.currentPlayerCiv.gold)
                assertNull(unit.currentTile.improvement)
                val move = command.action as com.unciv.pure.application.scenario.WorldAction.Move
                assertEquals(
                    com.unciv.pure.application.scenario.WorldResult.STALE,
                    commands.execute("Rome", command.copy(action = move.copy(x = 2f)))
                )
            }
        }
    }

    /** Изменение запаса движения после расчёта делает шаг неприменимым до подбора объекта. */
    @Test
    fun changedMovementInvalidatesPreparedStep() {
        withResourceMap { fixture, hero ->
            val adapter = com.unciv.logic.WorldCommandAdapter(fixture.game)
            val origin = hero.currentTile
            val gold = fixture.civilization.gold
            val target = fixture.game.tileMap[Vector2(1f, 0f)]
            val place = target.placeResource("Gold")
            val step = requireNotNull(adapter.prepareMove(adapter.movement(hero, target)))
            hero.currentMovement = 0.5f
            assertEquals(
                com.unciv.pure.application.scenario.WorldResult.STALE,
                step.execute("Rome")
            )
            assertSame(origin, hero.currentTile)
            assertSame(place, target.visitable)
            assertEquals(gold, fixture.civilization.gold)
            assertEquals(0.5f, hero.currentMovement, 0f)
            assertEquals(0L, adapter.stamp.revision)
        }
    }

    /** Проверяем замену объекта до посещения и повтор принятого запроса после загрузки. */
    @Test
    fun visitChecksObjectAndReplaysOnceAfterLoad() {
        withResourceMap { fixture, hero ->
            val game = fixture.game
            val tile = hero.currentTile
            val before = fixture.civilization.gold
            val movement = hero.currentMovement
            tile.placeResource("Gold")
            val adapter = com.unciv.logic.WorldCommandAdapter(game)
            val request = adapter.visit(hero)
            tile.removeImprovement()
            val replacement = tile.placeResource("Food")
            assertEquals(com.unciv.pure.application.scenario.WorldResult.INVALID, adapter.execute("Rome", request))
            assertSame(replacement, tile.visitable)
            assertEquals(0L, adapter.stamp.revision)
            assertEquals(before, fixture.civilization.gold)
            tile.removeImprovement()
            tile.placeResource("Gold")
            val valid = adapter.visit(hero)
            val applied = com.unciv.pure.application.scenario.WorldResult.APPLIED
            assertEquals(applied, adapter.execute("Rome", valid))
            assertNull(tile.improvement)
            assertEquals(before + 5, fixture.civilization.gold)
            val data = com.unciv.logic.UncivFiles.gameInfoToString(game.clone(), true)
            val loaded = com.unciv.logic.UncivFiles.gameInfoFromString(data)
            val restored = loaded.currentPlayerCiv.getCivUnits().single { it.id == hero.id }
            val commands = com.unciv.logic.WorldCommandAdapter(loaded)
            assertEquals(applied, commands.execute("Rome", valid))
            assertEquals(1L, commands.stamp.revision)
            assertEquals(before + 5, loaded.currentPlayerCiv.gold)
            assertEquals(movement, restored.currentMovement, 0f)
            assertNull(restored.currentTile.visitable)
        }
    }

    /** Один маршрут даёт одинаковый результат после фоновой подготовки и при прямом исполнении на копии. */
    @Test
    fun preparedAndDirectRoutesAssignSameDestination() {
        withResourceMap { fixture, hero ->
            hero.currentMovement = 2f
            val game = fixture.game
            val copy = game.clone().apply { setTransients() }
            val other = copy.currentPlayerCiv.getCivUnits().single { it.id == hero.id }
            val adapter = com.unciv.logic.WorldCommandAdapter(game)
            val target = game.tileMap[Vector2(5f, 0f)]
            val route = adapter.movement(hero, target)
            assertFalse(hero.movement.moveToChosenTile(target))
            assertEquals(0L, adapter.stamp.revision)
            assertEquals(2f, hero.currentMovement, 0f)
            val applied = com.unciv.pure.application.scenario.WorldResult.APPLIED
            assertEquals(applied, requireNotNull(adapter.prepareMove(route)).execute("Rome"))
            assertEquals(0L, com.unciv.logic.WorldCommandAdapter(copy).stamp.revision)
            assertEquals(applied, com.unciv.logic.WorldCommandAdapter(copy).execute("Rome", route))
            assertEquals("moveTo 5,0", hero.action)
            assertEquals(hero.action, other.action)
            assertEquals(hero.currentTile.position, other.currentTile.position)
            assertEquals(hero.currentMovement, other.currentMovement, 0f)
            assertEquals(
                hero.viewableTiles.map { it.position }.toSet(),
                other.viewableTiles.map { it.position }.toSet()
            )
        }
    }

    /** Подписчик видит награду до возврата из движения, но не может занять номер текущего запроса. */
    @Test
    fun pickupObserverCannotSubmitNestedMovement() {
        withResourceMap { fixture, hero ->
            val game = fixture.game
            val first = game.tileMap[Vector2(1f, 0f)]
            val next = game.tileMap[Vector2(2f, 0f)]
            first.placeResource("Gold")
            val gold = fixture.civilization.gold
            val adapter = com.unciv.logic.WorldCommandAdapter(game)
            val prepared = requireNotNull(adapter.prepareMove(adapter.movement(hero, first)))
            val applied = com.unciv.pure.application.scenario.WorldResult.APPLIED
            val nested = mutableListOf<com.unciv.pure.application.scenario.WorldResult>()
            game.observePickups {
                val other = com.unciv.logic.WorldCommandAdapter(game)
                nested.add(other.execute("Rome", other.movement(hero, next)))
            }.use {
                assertEquals(applied, prepared.execute("Rome"))
            }
            assertEquals(com.unciv.pure.application.scenario.WorldResult.BLOCKED, nested.single())
            assertSame(first, hero.currentTile)
            assertEquals(gold + 5, fixture.civilization.gold)
            assertEquals(1L, adapter.stamp.revision)
            assertEquals(applied, adapter.execute("Rome", adapter.movement(hero, next)))
            assertSame(next, hero.currentTile)
            assertEquals(2L, adapter.stamp.revision)
        }
    }
}
