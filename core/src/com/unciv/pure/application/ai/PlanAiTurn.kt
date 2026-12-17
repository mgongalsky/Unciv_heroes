package com.unciv.pure.application.ai

import com.unciv.pure.domain.ai.AiPlayStyle

/** Упорядочивает доступные задачи героя без обращения к карте и генератору случайности. */
object PlanAiTurn {
    enum class Task { FOUND, EXPLORE, COLLECT, CLEAR_GUARD }

    /** У охраны координаты указывают на противника, а ценность суммирует видимую добычу рядом с ним. */
    data class Goal(
        val task: Task, val x: Int, val y: Int, val distance: Int, val unseen: Int = 0,
        val reward: Int = 0, val threatRatio: Double? = null
    )

    /** Последнюю полевую армию сохраняем для развития и не рискуем ею в равном бою за добычу. */
    fun rank(style: AiPlayStyle, cities: Int, armies: Int, goals: List<Goal>): List<Goal> {
        fun eligible(goal: Goal): Boolean = when (goal.task) {
            Task.FOUND -> cities == 0 || armies > 1
            Task.EXPLORE -> true
            Task.COLLECT -> goal.reward > 0
            Task.CLEAR_GUARD -> goal.reward > 0 && goal.threatRatio != null &&
                goal.threatRatio >= 0.0 && goal.threatRatio <= (if (armies <= 1) 0.65 else 0.85)
        }
        fun score(goal: Goal): Int = when (goal.task) {
            Task.FOUND -> if (cities == 0 || goal.distance == 0) 1000 else style.expansion + 30 - 5 * goal.distance
            Task.EXPLORE -> style.exploration + goal.unseen * 4 - 4 * goal.distance
            Task.COLLECT -> 105 + goal.reward.coerceAtMost(60) - 6 * goal.distance
            Task.CLEAR_GUARD -> 96 + goal.reward.coerceAtMost(120) - 6 * goal.distance -
                (45 * requireNotNull(goal.threatRatio)).toInt()
        }
        return goals.filter(::eligible)
            .sortedWith(compareByDescending<Goal> { score(it) }.thenBy { it.distance }
                .thenBy { it.x }.thenBy { it.y }.thenBy { it.task })
    }
}
