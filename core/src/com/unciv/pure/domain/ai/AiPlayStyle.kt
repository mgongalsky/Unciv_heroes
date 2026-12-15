package com.unciv.pure.domain.ai

/** Приоритеты экспериментального игрока. Чем выше вес, тем ценнее цель на одинаковом расстоянии. */
enum class AiPlayStyle(val expansion: Int, val exploration: Int) {
    EXPAND(80, 40),
    SCOUT(40, 80)
}
