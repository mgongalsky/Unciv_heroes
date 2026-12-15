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
}
