package com.unciv.pure.domain.scenario

/** Условия счастья и ограничения действий по-разному трактуют отключённую механику. */
enum class HappinessRules {
    Disabled, Enabled;

    /** Бонусы и штрафы за уровень счастья действуют только при включённой механике. */
    fun isHappy(value: Float) = this == Enabled && value >= 0f
    fun below(value: Int, threshold: Int) = this == Enabled && value < threshold
    fun between(value: Int, minimum: Int, upperExclusive: Int) =
        this == Enabled && value >= minimum && value < upperExclusive

    /** При отключении счастье не может запретить самостоятельное действие, например основание города. */
    fun allowsAbove(value: Int, threshold: Int) = this == Disabled || value > threshold
}
