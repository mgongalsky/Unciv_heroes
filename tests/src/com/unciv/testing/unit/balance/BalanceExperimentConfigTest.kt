package com.unciv.testing.unit.balance

import com.unciv.testing.simulations.BalanceExperimentConfig
import org.junit.Assert.assertEquals
import org.junit.Test

/** Проверяет параметры эксперимента без загрузки правил и запуска боёв. */
class BalanceExperimentConfigTest {
    /** Полная выборка учитывает оба направления атаки и бои одинаковых типов войск. */
    @Test
    fun `full overview includes both attack directions and mirrors`() {
        val config = BalanceExperimentConfig()
        assertEquals(10000, config.totalCells(5))
        assertEquals(200000, config.totalBattles(5))
        assertEquals((0L until 20L).toList(), config.seeds())
    }

    /** Начальное значение задаёт воспроизводимую последовательность. */
    @Test
    fun `seed offset is reproducible`() {
        assertEquals(listOf(42L, 43L, 44L), BalanceExperimentConfig(3, 1, 42).seeds())
    }

    /** Пустая выборка не даёт результата для сравнения. */
    @Test(expected = IllegalArgumentException::class)
    fun `empty sample is rejected`() {
        BalanceExperimentConfig(battlesPerCell = 0)
    }

    /** Диапазон начальных значений должен помещаться в Long. */
    @Test(expected = IllegalArgumentException::class)
    fun `overflowing seed range is rejected`() {
        BalanceExperimentConfig(firstSeed = Long.MAX_VALUE)
    }
}
