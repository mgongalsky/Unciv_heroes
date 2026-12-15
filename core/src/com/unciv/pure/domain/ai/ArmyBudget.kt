package com.unciv.pure.domain.ai

import com.unciv.pure.domain.scenario.TurnEconomy
import kotlin.math.floor

/** Ограничения найма и снабжения для стратегической симуляции. */
object ArmyBudget {
    /** Учитываем уже заказанные войска и риск роспуска до следующего начисления. */
    fun canRecruit(balance: Int, income: Float, cities: Int, military: Int, queued: Int): Boolean {
        val changes = TurnEconomy.changes(income, 0f, 0f, 0f)
        if (cities == 0 || changes.disbandCount(balance, false) > 0) return false
        val total = military + queued
        if (total == 0) return true
        return total < (cities + 2).coerceIn(4, 7) && changes.gold >= 0 && balance >= 0
    }

    /** Выбираем самый крупный целый отряд, после ухода которого останется минимум десять защитников. */
    fun reinforcement(amounts: List<Int>): Int? {
        val total = amounts.sumOf { it.coerceAtLeast(0).toLong() }
        return amounts.indices.filter { amounts[it] > 0 && total - amounts[it] >= 10 }
            .maxByOrNull { amounts[it] }
    }

    /** Передаём только целые порции, оставляя в городе пять единиц еды. */
    fun provisions(stored: Int, carried: Float, capacity: Float): Int =
        minOf((stored.coerceAtLeast(0) - 5).coerceAtLeast(0), floor(capacity - carried).toInt().coerceAtLeast(0))
}
