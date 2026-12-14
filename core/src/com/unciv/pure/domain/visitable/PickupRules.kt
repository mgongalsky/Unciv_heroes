package com.unciv.pure.domain.visitable

/** Одноразовые объекты карты. Имена соответствуют улучшениям в игровых данных. */
enum class PickupKind {
    Gold, Food, Production, Science, Happiness;

    companion object {
        private val byName = values().associateBy { it.name }

        /** Обычные улучшения обрабатываются отдельными правилами посещения. */
        fun fromImprovement(name: String?): PickupKind? = byName[name]
    }
}

/** Изменения запасов владельца и выбранного города за один подбор. */
data class PickupReward(
    val gold: Int = 0,
    val food: Int = 0,
    val production: Int = 0,
    val science: Int = 0
)

/** Определяет награду по виду добычи и наличию получателя. */
object PickupRules {
    /** Пустая награда сохраняет правило исчезновения объекта даже при отсутствии получателя. */
    fun reward(kind: PickupKind, hasCity: Boolean, hasResearch: Boolean): PickupReward = when (kind) {
        PickupKind.Gold -> PickupReward(gold = 5)
        PickupKind.Food -> if (hasCity) PickupReward(gold = 20, food = 20) else PickupReward()
        PickupKind.Production -> if (hasCity) PickupReward(production = 40) else PickupReward()
        PickupKind.Science -> if (hasResearch) PickupReward(science = 30) else PickupReward()
        PickupKind.Happiness -> PickupReward()
    }
}
