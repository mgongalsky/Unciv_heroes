package com.unciv.testing.pure.application.mapgeneration

import com.unciv.pure.application.mapgeneration.PlanAdventureMap
import com.unciv.pure.application.mapgeneration.PlanAdventureMap.Cell
import com.unciv.pure.domain.mapgeneration.AdventureRewards
import com.unciv.pure.domain.visitable.PickupKind
import org.junit.Assert.*
import org.junit.Test

/** Проверяет размещение на гексах без зависимости от игрового мира. */
class PlanAdventureMapTest {
    private val kinds = listOf(PickupKind.Gold, PickupKind.Production, PickupKind.Food, PickupKind.Science)

    /** Прямоугольный фрагмент аксиальной сетки с двумя стартовыми деревнями. */
    private fun grid(width: Int = 24, height: Int = 18): List<Cell> = List(width * height) { i ->
        val x = i % width
        val y = i / width
        val neighbors = listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1, 1 to 1, -1 to -1)
            .map { (dx, dy) -> x + dx to y + dy }
            .filter { (a, b) -> a in 0 until width && b in 0 until height }
            .map { (a, b) -> a + b * width }
        val start = i == 0 || i == width * height - 1
        Cell(neighbors, start = start, village = start)
    }

    /** Независимый обход исключает сразу все зоны охраны. */
    private fun reachable(cells: List<Cell>, blocked: Set<Int>, start: Int): Set<Int> {
        val visited = mutableSetOf(start)
        val queue = java.util.ArrayDeque<Int>()
        queue.add(start)
        while (queue.isNotEmpty()) for (next in cells[queue.removeFirst()].neighbors)
            if (next !in blocked && visited.add(next)) queue.add(next)
        return visited
    }

    /** Повтор с тем же seed стабилен, другой seed меняет размещение, исходные клетки сохраняются. */
    @Test fun deterministicAndDoesNotMutateInput() {
        val cells = grid()
        val first = PlanAdventureMap.generate(cells, 42L, kinds)
        assertEquals(first, PlanAdventureMap.generate(cells, 42L, kinds))
        assertNotEquals(first, PlanAdventureMap.generate(cells, 43L, kinds))
        assertEquals(grid(), cells)
        assertTrue(first.newVillages.isNotEmpty())
        assertTrue(first.roads.containsAll(first.newVillages + setOf(0, cells.lastIndex)))
    }

    /** На просторной сетке каждой деревне доступны несколько групп, а все подходы остаются связными. */
    @Test
    fun guardsProtectRewardsWithoutCuttingRoutes() {
        val cells = grid()
        for (seed in 1L..20L) {
            val plan = PlanAdventureMap.generate(cells, seed, kinds)
            val villages = plan.newVillages + setOf(0, cells.lastIndex)
            val label = "seed=$seed деревень=${villages.size} отрядов=${plan.guards.size}"
            assertTrue(label, plan.guards.size >= villages.size * 2)
            for (village in villages) {
                var nearby = setOf(village)
                repeat(7) { nearby = nearby + nearby.flatMap { cells[it].neighbors } }
                assertTrue("$label деревня=$village", plan.guards.count { it.cell in nearby } >= 2)
            }
            assertEquals(kinds.toSet(), plan.guards.flatMap { it.rewards.values }.toSet())
            assertTrue(plan.guards.map { it.amount }.distinct().size > 1)
            val blocked = mutableSetOf<Int>()
            for (guard in plan.guards) {
                val ring = cells[guard.cell].neighbors
                for (cell in ring + guard.cell) assertTrue(
                    "Пересечение зон при seed=$seed",
                    blocked.add(cell)
                )
                assertTrue(guard.rewards.size in 1..3)
                assertEquals(guard.rewards.size, guard.rewards.values.distinct().size)
                assertTrue(ring.containsAll(guard.rewards.keys))
                assertEquals(
                    AdventureRewards.guardCount(guard.rewards.values.toList()),
                    guard.amount
                )
            }
            val free = reachable(cells, blocked, 0)
            assertEquals(cells.size - blocked.size, free.size)
            assertTrue(free.size * 100 >= cells.size * 70)
            assertTrue(free.containsAll(plan.roads + plan.freeRewards.keys + villages))
            for (guard in plan.guards) assertTrue(cells[guard.cell].neighbors.any { near ->
                near !in guard.rewards && cells[near].neighbors.any { it in free }
            })
        }
    }

    /** Стартовое золото доступно с обеих сторон до основания городов. */
    @Test fun startsHaveFreeGoldAndSpace() {
        val cells = grid()
        val plan = PlanAdventureMap.generate(cells, 7L, kinds)
        for (start in listOf(0, cells.lastIndex)) {
            var area = setOf(start)
            repeat(3) { area = area + area.flatMap { cells[it].neighbors } }
            assertTrue(area.any { plan.freeRewards[it] == PickupKind.Gold })
            assertTrue(plan.guards.none { guard -> guard.cell in area || cells[guard.cell].neighbors.any { it in area } })
        }
    }

    /** Длинный узкий проход не превращается в обязательную цепочку боёв даже без дороги. */
    @Test fun preservesSinglePassage() {
        val cells = List(100) { i -> Cell(listOf(i - 1, i + 1).filter { it in 0..99 }, start = i == 0) }
        val plan = PlanAdventureMap.generate(cells, 3L, kinds, allowVillages = false)
        assertTrue(plan.roads.isEmpty())
        assertTrue(plan.guards.isEmpty())
        assertTrue(plan.freeRewards.isNotEmpty())
    }

    /** Отключённые механики не создают заменителей и не мешают соединять имеющиеся деревни. */
    @Test fun respectsDisabledFeaturesAndMissingRules() {
        val cells = grid()
        val peaceful = PlanAdventureMap.generate(cells, 5L, kinds, allowGuards = false, allowVillages = false)
        assertTrue(peaceful.guards.isEmpty())
        assertTrue(peaceful.newVillages.isEmpty())
        assertTrue(peaceful.freeRewards.isNotEmpty())
        assertTrue(peaceful.roads.isNotEmpty())
        val empty = PlanAdventureMap.generate(cells, 5L, emptyList())
        assertTrue(empty.freeRewards.isEmpty() && empty.guards.isEmpty())
        assertTrue(PlanAdventureMap.generate(emptyList(), 1L, kinds).roads.isEmpty())
    }

    /** Занятые клетки не получают новые объекты, даже если свободных позиций нет. */
    @Test fun avoidsOccupiedCells() {
        val cells = grid().map { it.copy(available = false) }
        val plan = PlanAdventureMap.generate(cells, 42L, kinds)
        assertTrue(plan.guards.isEmpty() && plan.freeRewards.isEmpty() && plan.newVillages.isEmpty())
    }
}
