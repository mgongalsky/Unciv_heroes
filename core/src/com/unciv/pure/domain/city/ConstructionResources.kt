package com.unciv.pure.domain.city

/** Неизменяемое количество стройматериалов для запаса цивилизации, дохода или цены. */
data class ConstructionResources(
    val lumber: Int = 0,
    val stone: Int = 0,
    val clay: Int = 0
) {
    init {
        require(lumber >= 0 && stone >= 0 && clay >= 0) { "Количество стройматериалов не может быть отрицательным" }
    }

    /** Ноль означает пустой запас, null — ресурс с другими правилами учёта. */
    operator fun get(resourceName: String): Int? = when (resourceName) {
        "Lumber" -> lumber
        "Stone" -> stone
        "Clay" -> clay
        else -> null
    }

    /** Каждый счётчик ограничен диапазоном сохранённого целого числа. */
    operator fun plus(income: ConstructionResources): ConstructionResources {
        fun add(current: Int, amount: Int) = (current.toLong() + amount).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        return ConstructionResources(add(lumber, income.lumber), add(stone, income.stone), add(clay, income.clay))
    }

    /** Возвращает остаток после полной оплаты или null при нехватке хотя бы одного материала. */
    fun spend(cost: ConstructionResources): ConstructionResources? {
        if (lumber < cost.lumber || stone < cost.stone || clay < cost.clay) return null
        return ConstructionResources(lumber - cost.lumber, stone - cost.stone, clay - cost.clay)
    }

    companion object {
        private val empty = ConstructionResources()
        private val oneLumber = ConstructionResources(lumber = 1)
        private val oneStone = ConstructionResources(stone = 1)
        private val oneClay = ConstructionResources(clay = 1)

        /** Житель добывает одну единицу только на открытой залежи с исправным подходящим улучшением. */
        fun fromTile(
            resourceName: String?,
            owned: Boolean,
            worked: Boolean,
            revealed: Boolean,
            hasMatchingImprovement: Boolean
        ): ConstructionResources {
            if (!owned || !worked || !revealed || !hasMatchingImprovement) return empty
            return when (resourceName) {
                "Lumber" -> oneLumber
                "Stone" -> oneStone
                "Clay" -> oneClay
                else -> empty
            }
        }
    }
}
