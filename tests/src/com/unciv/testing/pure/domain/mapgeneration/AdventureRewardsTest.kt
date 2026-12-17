package com.unciv.testing.pure.domain.mapgeneration

import com.unciv.pure.domain.visitable.PickupKind
import org.junit.Assert.*
import org.junit.Test
import com.unciv.pure.domain.mapgeneration.AdventureRewards

/** Сопоставляет полезность добычи с численностью однотипной охраны. */
class AdventureRewardsTest {
    /** Стартовое золото применимо до основания города, остальные находки требуют получателя. */
    @Test fun valuesOnlyApplicableRewards() {
        assertTrue(AdventureRewards.value(PickupKind.Gold, false, false) > 0)
        for (kind in listOf(PickupKind.Food, PickupKind.Production)) {
            assertEquals(0, AdventureRewards.value(kind, false, true))
            assertTrue(AdventureRewards.value(kind, true, false) > 0)
        }
        assertEquals(0, AdventureRewards.value(PickupKind.Science, true, false))
        assertTrue(AdventureRewards.value(PickupKind.Science, false, true) > 0)
        assertEquals(0, AdventureRewards.value(PickupKind.Happiness, true, true))
    }

    /** За более ценный одиночный объект отвечает более многочисленный отряд. */
    @Test fun expensivePickupGetsStrongerGuard() {
        val gold = AdventureRewards.guardCount(listOf(PickupKind.Gold))
        assertTrue(gold > 0)
        for (kind in listOf(PickupKind.Food, PickupKind.Science, PickupKind.Production))
            assertTrue(AdventureRewards.guardCount(listOf(kind)) > gold)
    }

    /** Учитывается вся группа, включая несколько одинаковых находок. Порядок не влияет на результат. */
    @Test fun increasingStashRaisesStrength() {
        val stash = listOf(PickupKind.Gold, PickupKind.Gold, PickupKind.Production)
        val sizes = (1..3).map { AdventureRewards.guardCount(stash.take(it)) }
        assertTrue(sizes.zipWithNext().all { (a, b) -> a < b })
        assertEquals(sizes.last(), AdventureRewards.guardCount(stash.reversed()))
    }

    /** За пустой объект охрану не ставим, в список доступной добычи он не попадает. */
    @Test fun excludesEmptyRewards() {
        assertEquals(0, AdventureRewards.guardCount(emptyList()))
        assertEquals(0, AdventureRewards.guardCount(listOf(PickupKind.Happiness)))
        assertEquals(listOf(PickupKind.Gold), AdventureRewards.available(setOf("Happiness", "Gold", "Farm")))
        assertTrue(AdventureRewards.available(emptySet()).isEmpty())
    }

    /** Состав зависит только от доступных улучшений и не меняет входную коллекцию. */
    @Test fun respectsRulesAndStableOrder() {
        val rules = linkedSetOf("Science", "Production", "Gold", "Food")
        val first = AdventureRewards.available(rules)
        assertEquals(first, AdventureRewards.available(rules.reversed().toSet()))
        assertEquals(4, first.size)
        assertEquals(listOf("Science", "Production", "Gold", "Food"), rules.toList())
    }
    @Test
    fun expensiveSoldiersAreFewerAtEqualBudget() {
        assertEquals(listOf(30, 8, 3, 3, 2), listOf(1, 4, 9, 12, 15).map {
            AdventureRewards.affordableCount(30, it)
        })
        assertNull(AdventureRewards.affordableCount(9, 15))
        assertNull(AdventureRewards.affordableCount(10, 0))
        assertNull(AdventureRewards.affordableCount(0, 1))
        for (budget in 1..50) for (cost in 1..20) {
            val count = AdventureRewards.affordableCount(budget, cost) ?: continue
            assertTrue(count > 0 && kotlin.math.abs(count * cost - budget) * 5 <= budget)
        }
    }
}
