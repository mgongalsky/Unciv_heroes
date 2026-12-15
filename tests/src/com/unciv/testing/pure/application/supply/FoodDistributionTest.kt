package com.unciv.testing.pure.application.supply

import com.unciv.pure.application.CalculateFoodDistributionUseCase
import com.unciv.pure.domain.hero.FoodDistributionState
import org.junit.Assert.assertEquals
import org.junit.Test

/** Расчёт распределения припасов до применения изменений к городу и герою. */
class FoodDistributionTest {
    /** На обоих концах шкалы и в исходной позиции сохраняется общий запас. */
    @Test fun sliderPreservesTotalFood() {
        val initial = FoodDistributionState(3f, 7f, 10f, 10f)
        for (position in listOf(0f, 3f, 10f)) {
            val result = CalculateFoodDistributionUseCase.execute(initial, position, 2f)
            assertEquals(position, result.state.currFoodHero, 0.0001f)
            assertEquals(10f - position, result.state.currFoodCity, 0.0001f)
        }
    }

    /** При заполненном почти до предела складе нулевая позиция возвращает только свободное место. */
    @Test fun cityCapacityLimitsReturn() {
        val initial = FoodDistributionState(4f, 9f, 10f, 10f)
        val result = CalculateFoodDistributionUseCase.execute(initial, 0f, 2f)
        assertEquals(3f, result.state.currFoodHero, 0.0001f)
        assertEquals(10f, result.state.currFoodCity, 0.0001f)
        assertEquals(1, result.foodDurationTurns)
    }

    /** Нулевой расход оставляет запас бессрочным. */
    @Test fun noMaintenanceGivesUnlimitedDuration() {
        val initial = FoodDistributionState(3f, 7f, 10f, 10f)
        val result = CalculateFoodDistributionUseCase.execute(initial, 3f, 0f)
        assertEquals(Int.MAX_VALUE, result.foodDurationTurns)
        assertEquals(initial, result.state)
    }
}
