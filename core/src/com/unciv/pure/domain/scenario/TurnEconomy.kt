package com.unciv.pure.domain.scenario

import kotlin.math.pow

/** Целые начисления за завершённый ход по общей статистике до расформирования войск. */
data class TurnChanges(val gold: Int, val culture: Int, val science: Int, val faith: Int) {
    /** Первая сотня долга не приводит к потере войск. Наличие подходящих юнитов проверяет мир. */
    fun disbandCount(balance: Int, barbarian: Boolean): Int =
        if (barbarian || gold >= 0 || balance >= -100) 0 else balance / -100 - 1
}

/** Экономика хода после применения условий местности, правил нации и скидок конкретных юнитов. */
object TurnEconomy {
    fun changes(gold: Float, culture: Float, science: Float, faith: Float) =
        TurnChanges(gold.toInt(), culture.toInt(), science.toInt(), faith.toInt())

    /** Сохраняем точность суммирования и порядок операций исходной формулы содержания. */
    fun maintenance(costs: List<Float>, freeUnits: Int, turn: Int, totalTurns: Int, modifier: Float): Int {
        val paid = costs.sortedDescending().asSequence().drop(freeUnits)
            .sumOf { it.toDouble() }.coerceAtLeast(0.0).toFloat()
        val progress = (turn / totalTurns.toFloat()).coerceAtMost(1f)
        val cost = 0.5f * paid * (1 + progress)
        return (cost.pow(1 + progress / 3) * modifier).toInt()
    }
}
