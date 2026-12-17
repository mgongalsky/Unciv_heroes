package com.unciv.testing.pure.application.ai

import com.unciv.pure.application.ai.PlanAiTurn.Goal
import com.unciv.pure.application.ai.PlanAiTurn.Task
import com.unciv.pure.domain.ai.AiPlayStyle
import org.junit.Assert.*
import org.junit.Test
import com.unciv.pure.application.ai.PlanAiTurn

/** Выбор задач на одних и тех же доступных целях. */
class PlanAiTurnTest {
    private val village = Goal(Task.FOUND, 1, 2, 2)
    private val frontier = Goal(Task.EXPLORE, 3, 1, 2, 2)

    /** Различие весов меняет выбор без изменения входного списка. */
    @Test fun weightsChangePriority() {
        val goals = listOf(village, frontier)
        assertEquals(village, PlanAiTurn.rank(AiPlayStyle.EXPAND, 1, 2, goals).first())
        assertEquals(frontier, PlanAiTurn.rank(AiPlayStyle.SCOUT, 1, 2, goals).first())
        assertEquals(listOf(village, frontier), goals)
    }

    /** Единственная армия может основать столицу, но не расходуется ради второго города. */
    @Test fun protectsLastArmy() {
        val goals = listOf(village, frontier)
        assertEquals(listOf(frontier), PlanAiTurn.rank(AiPlayStyle.EXPAND, 1, 1, goals))
        assertEquals(village, PlanAiTurn.rank(AiPlayStyle.SCOUT, 0, 1, goals).first())
        assertTrue(PlanAiTurn.rank(AiPlayStyle.EXPAND, 1, 1, listOf(village)).isEmpty())
    }

    /** Порядок обхода карты не меняет выбор равноценных клеток. */
    @Test fun tiesUseCoordinates() {
        val left = frontier.copy(x = -1)
        val goals = listOf(frontier, left)
        for (order in listOf(goals, goals.reversed()))
            assertEquals(left, PlanAiTurn.rank(AiPlayStyle.SCOUT, 1, 2, order).first())
    }

    /** Полезная близкая добыча опережает разведку, но не первую столицу. Дальний крюк снижает приоритет. */
    @Test
    fun balancesCollectionAgainstExpansionAndTravel() {
        val gold = Goal(Task.COLLECT, 2, 1, 1, reward = 5)
        val goals = listOf(frontier, gold, village, gold.copy(reward = 0))
        assertEquals(village, PlanAiTurn.rank(AiPlayStyle.SCOUT, 0, 1, goals).first())
        assertEquals(listOf(gold, frontier), PlanAiTurn.rank(AiPlayStyle.SCOUT, 1, 1, goals))
        assertEquals(
            frontier,
            PlanAiTurn.rank(AiPlayStyle.SCOUT, 1, 1, listOf(frontier, gold.copy(distance = 12)))
                .first()
        )
    }

    /** Награда не оправдывает неизвестный риск. Последняя армия принимает только явно выгодный бой. */
    @Test
    fun rejectsUnknownOrExcessiveThreat() {
        val guard = Goal(Task.CLEAR_GUARD, 2, 0, 2, reward = 120)
        val unsafe = listOf(
            guard, guard.copy(threatRatio = Double.NaN), guard.copy(threatRatio = 1.2),
            guard.copy(threatRatio = 0.2, reward = 0), guard.copy(threatRatio = 0.86)
        )
        assertTrue(PlanAiTurn.rank(AiPlayStyle.SCOUT, 1, 2, unsafe).isEmpty())
        val marginal = guard.copy(threatRatio = 0.85)
        assertTrue(PlanAiTurn.rank(AiPlayStyle.SCOUT, 1, 1, listOf(marginal)).isEmpty())
        assertEquals(marginal, PlanAiTurn.rank(AiPlayStyle.SCOUT, 1, 2, listOf(marginal)).single())
        assertEquals(
            1,
            PlanAiTurn.rank(AiPlayStyle.SCOUT, 1, 1, listOf(guard.copy(threatRatio = 0.65))).size
        )
    }

    /** При равной добыче предпочтительна слабая охрана, а при равной угрозе важнее суммарная ценность. */
    @Test
    fun comparesLootAndExpectedLosses() {
        val best = Goal(Task.CLEAR_GUARD, 3, 0, 2, reward = 80, threatRatio = 0.25)
        val goals = listOf(
            best.copy(x = 1, reward = 5),
            best.copy(x = 2, threatRatio = 0.6),
            best,
            frontier
        )
        assertEquals(best, PlanAiTurn.rank(AiPlayStyle.SCOUT, 1, 2, goals).first())
    }
}
