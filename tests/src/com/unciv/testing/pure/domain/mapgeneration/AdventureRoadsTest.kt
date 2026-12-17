package com.unciv.testing.pure.domain.mapgeneration

import com.unciv.pure.domain.mapgeneration.AdventureRoads
import org.junit.Assert.*
import org.junit.Test

/** Проверяет форму дорожной сети на небольших графах проходимой суши. */
class AdventureRoadsTest {
    /** Каждое ребро описывает соседство в обе стороны, включая переход через край карты. */
    private fun graph(size: Int, vararg edges: Pair<Int, Int>): List<List<Int>> {
        val neighbors = List(size) { mutableListOf<Int>() }
        for ((a, b) in edges) {
            neighbors[a].add(b)
            neighbors[b].add(a)
        }
        return neighbors
    }

    /** По равнине выгоднее пройти лишнюю клетку, чем строить через дорогой перевал. */
    @Test fun detoursAroundExpensiveTerrain() {
        val land = graph(5, 0 to 1, 1 to 4, 0 to 2, 2 to 3, 3 to 4)
        val costs = listOf(1, 5, 1, 1, 1)
        assertEquals(setOf(0, 2, 3, 4), AdventureRoads.connect(land, costs, listOf(0, 4)))
        assertEquals(listOf(1, 5, 1, 1, 1), costs)
    }

    /** Третья деревня подключается к середине общей дороги, обходная ветка остаётся пустой. */
    @Test fun branchesFromExistingRoad() {
        val land = graph(8, 0 to 1, 1 to 2, 2 to 3, 1 to 4, 4 to 5, 0 to 6, 6 to 7, 7 to 5)
        val roads = AdventureRoads.connect(land, List(8) { 1 }, listOf(0, 3, 5))
        assertEquals(setOf(0, 1, 2, 3, 4, 5), roads)
        assertTrue(roads.filter { cell -> land[cell].count { it in roads } == 1 }.all { it in setOf(0, 3, 5) })
    }

    /** На двух островах получаются независимые сети, одинокая деревня не получает обрывок дороги. */
    @Test fun connectsOnlyReachablePairs() {
        val land = graph(9, 0 to 1, 1 to 2, 3 to 4, 4 to 5, 6 to 7, 7 to 8)
        val costs = List(9) { 1 }
        assertEquals(setOf(0, 1, 2, 3, 4, 5), AdventureRoads.connect(land, costs, listOf(6, 5, 2, 0, 3, 6)))
        assertTrue(AdventureRoads.connect(land, costs, listOf(0, 3, 6)).isEmpty())
        assertTrue(AdventureRoads.connect(emptyList(), emptyList(), emptyList()).isEmpty())
    }

    /** Равные маршруты выбираются одинаково при любом порядке входных целей и соседей. */
    @Test fun resolvesTiesByStableCellIndex() {
        val land = graph(4, 0 to 2, 2 to 3, 0 to 1, 1 to 3)
        val costs = List(4) { 1 }
        val first = AdventureRoads.connect(land, costs, listOf(0, 3))
        assertEquals(setOf(0, 1, 3), first)
        assertEquals(first, AdventureRoads.connect(land.map { it.reversed() }, costs, listOf(3, 0)))
    }

    /** Сумма стоимостей не должна переполняться даже на дорогом маршруте. */
    @Test fun largeCostsRemainComparable() {
        val land = graph(5, 0 to 1, 1 to 2, 2 to 4, 0 to 3, 3 to 4)
        val costs = listOf(1, 2, Int.MAX_VALUE, 10, 1)
        assertEquals(setOf(0, 3, 4), AdventureRoads.connect(land, costs, listOf(0, 4)))
    }

    /** Некорректный снимок отклоняется до поиска, даже если целей ещё нет. */
    @Test fun rejectsInvalidGraphAndCosts() {
        val land = graph(2, 0 to 1)
        fun rejected(block: () -> Unit) {
            assertTrue(runCatching(block).exceptionOrNull() is IllegalArgumentException)
        }
        rejected { AdventureRoads.connect(land, listOf(1), emptyList()) }
        rejected { AdventureRoads.connect(land, listOf(1, 0), emptyList()) }
        rejected { AdventureRoads.connect(land, listOf(1, 1), listOf(-1)) }
        rejected { AdventureRoads.connect(listOf(listOf(2)), listOf(1), emptyList()) }
        rejected { AdventureRoads.connect(listOf(listOf(1), emptyList()), listOf(1, 1), emptyList()) }
    }
}
