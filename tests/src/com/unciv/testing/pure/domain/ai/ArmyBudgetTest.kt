package com.unciv.testing.pure.domain.ai

import com.unciv.pure.domain.ai.ArmyBudget
import org.junit.Assert.*
import org.junit.Test

/** Границы расходов и резервов города. */
class ArmyBudgetTest {
    /** Заказы других городов занимают доступные места ещё до выпуска. */
    @Test fun limitsRecruitment() {
        assertTrue(ArmyBudget.canRecruit(20, 1f, 2, 3, 0))
        assertFalse(ArmyBudget.canRecruit(20, 1f, 2, 3, 1))
        assertFalse(ArmyBudget.canRecruit(20, -1f, 2, 1, 0))
        assertFalse(ArmyBudget.canRecruit(20, 1f, 0, 0, 0))
    }

    /** Первую армию восстанавливаем, если она не подлежит немедленному роспуску. */
    @Test fun usesActualDisbandThreshold() {
        assertTrue(ArmyBudget.canRecruit(-199, -1f, 1, 0, 0))
        assertFalse(ArmyBudget.canRecruit(-200, -1f, 1, 0, 0))
        assertTrue(ArmyBudget.canRecruit(-200, -0.9f, 1, 0, 0))
    }

    /** Пустые слоты и последний отряд остаются в городе. */
    @Test fun preservesDefenders() {
        assertNull(ArmyBudget.reinforcement(listOf(0, 35, 0)))
        assertEquals(1, ArmyBudget.reinforcement(listOf(35, 5)))
        assertEquals(0, ArmyBudget.reinforcement(listOf(35, 20)))
    }

    /** Дробный остаток вместимости не создаёт бесплатную еду. */
    @Test fun keepsWholeFoodReserve() {
        assertEquals(0, ArmyBudget.provisions(5, 0f, 10f))
        assertEquals(2, ArmyBudget.provisions(7, 0f, 10f))
        assertEquals(3, ArmyBudget.provisions(20, 6.2f, 10f))
        assertEquals(0, ArmyBudget.provisions(20, 11f, 10f))
    }
}
