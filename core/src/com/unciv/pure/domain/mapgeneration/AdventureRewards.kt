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

    /**
     * Численность в эквиваленте крестьян для группы из соседних находок.
     * При стартовой армии в 25 крестьян одна находка даёт лёгкую цель,
     * а три крупных награды требуют пополнения армии.
     */
    fun guardCount(stash: List<PickupKind>): Int {
        val total = stash.sumOf { value(it) }
        return if (total == 0) 0 else 4 + total / 3
    }
}
