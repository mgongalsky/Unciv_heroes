package com.unciv.pure.domain.mapgeneration

import com.unciv.pure.domain.visitable.PickupKind
import com.unciv.pure.domain.visitable.PickupRules

/** Общая оценка добычи для генерации и выбора цели героем. Начисления остаются в PickupRules. */
object AdventureRewards {
    /** Для генерации предполагаем развитую сторону. При выборе цели ИИ передаёт фактическое состояние. */
    fun value(kind: PickupKind, hasCity: Boolean = true, hasResearch: Boolean = true): Int {
        val reward = PickupRules.reward(kind, hasCity, hasResearch)
        return reward.gold + reward.food + reward.production + reward.science
    }

    /** Порядок определён перечислением, чтобы порядок чтения игровых данных не влиял на seed. */
    fun available(improvements: Set<String>): List<PickupKind> =
        PickupKind.values().filter { it.name in improvements && value(it) > 0 }

    /** Бюджет в эквиваленте крестьян растёт с ценностью всего запаса. */
    fun guardCount(stash: List<PickupKind>): Int {
        val total = stash.sumOf { value(it) }
        return if (total == 0) 0 else 8 + total / 3
    }

    /** Округляем до целого бойца. Отклонение от бюджета допускается в пределах 20%. */
    fun affordableCount(budget: Int, cost: Int): Int? {
        if (budget <= 0 || cost <= 0) return null
        val count = (budget.toLong() + cost / 2) / cost
        val difference = kotlin.math.abs(count * cost - budget)
        return count.toInt().takeIf { it > 0 && difference * 5 <= budget }
    }
}
