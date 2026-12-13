package com.unciv.testing.pure.domain.scenario

import com.unciv.pure.domain.scenario.TurnEconomy
import org.junit.Assert.assertEquals
import org.junit.Test

/** Проверяет расчёт расходов и начислений без игрового мира. */
class TurnEconomyTest {
    /** Бесплатные места покрывают самых дорогих юнитов, исходный порядок не меняется. */
    @Test fun mostExpensiveUnitsAreFree() {
        val costs = mutableListOf(0.5f, 8f, 1f, 2f, 0.5f)
        assertEquals(2, TurnEconomy.maintenance(costs, 1, 0, 100, 1f))
        assertEquals(listOf(0.5f, 8f, 1f, 2f, 0.5f), costs)
        assertEquals(0, TurnEconomy.maintenance(costs, 6, 100, 100, 1f))
    }

    /** Рост цены останавливается в конце шкалы скорости, множитель ИИ применяется до округления. */
    @Test fun progressIsCappedAndModifierPrecedesTruncation() {
        val costs = List(8) { 1f }
        assertEquals(4, TurnEconomy.maintenance(costs, 0, 0, 100, 1f))
        assertEquals(16, TurnEconomy.maintenance(costs, 0, 100, 100, 1f))
        assertEquals(16, TurnEconomy.maintenance(costs, 0, 200, 100, 1f))
        assertEquals(3, TurnEconomy.maintenance(listOf(1f, 1f, 1f), 0, 0, 100, 2f))
    }

    /** Золото, культура, наука и вера отбрасывают дробную часть независимо, включая убытки. */
    @Test fun yieldsTruncateTowardZero() {
        val changes = TurnEconomy.changes(-2.9f, 3.8f, 0.9f, 4.5f)
        assertEquals(-2, changes.gold)
        assertEquals(3, changes.culture)
        assertEquals(0, changes.science)
        assertEquals(4, changes.faith)
    }

    /** Потеря войск зависит от долга до начисления, отрицательного дохода и принадлежности варварам. */
    @Test fun disbandingUsesOpeningBalanceAndWholeLoss() {
        val loss = TurnEconomy.changes(-1f, 0f, 0f, 0f)
        assertEquals(0, loss.disbandCount(-199, false))
        assertEquals(1, loss.disbandCount(-200, false))
        assertEquals(2, loss.disbandCount(-300, false))
        assertEquals(0, loss.disbandCount(-300, true))
        assertEquals(0, TurnEconomy.changes(-0.9f, 0f, 0f, 0f).disbandCount(-300, false))
    }
}
