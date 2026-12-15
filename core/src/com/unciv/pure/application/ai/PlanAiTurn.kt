package com.unciv.pure.application.ai

import com.unciv.pure.domain.ai.AiPlayStyle

/** Упорядочивает доступные задачи героя без обращения к карте и генератору случайности. */
object PlanAiTurn {
    enum class Task { FOUND, EXPLORE }

    /** Координаты используются также для воспроизводимого разрешения равных оценок. */
    data class Goal(val task: Task, val x: Int, val y: Int, val distance: Int, val unseen: Int = 0)

    /** Последнюю полевую армию сохраняем, кроме основания первого города. */
    fun rank(style: AiPlayStyle, cities: Int, armies: Int, goals: List<Goal>): List<Goal> {
        fun score(goal: Goal): Int = when (goal.task) {
            Task.FOUND -> if (cities == 0 || goal.distance == 0) 1000 else style.expansion + 30 - 5 * goal.distance
            Task.EXPLORE -> style.exploration + goal.unseen * 4 - 4 * goal.distance
        }
        return goals.filter { it.task != Task.FOUND || cities == 0 || armies > 1 }
            .sortedWith(compareByDescending<Goal> { score(it) }.thenBy { it.distance }
                .thenBy { it.x }.thenBy { it.y }.thenBy { it.task })
    }
}
