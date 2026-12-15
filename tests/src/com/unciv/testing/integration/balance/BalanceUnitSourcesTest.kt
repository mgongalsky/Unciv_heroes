package com.unciv.testing.integration.balance

import com.unciv.testing.simulations.BalanceUnitSources
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** Проверяет загрузку характеристик для эксперимента на границе с игровым набором правил и JSON. */
class BalanceUnitSourcesTest {
    /** Значения из JSON заменяют характеристики поставляемых войск. */
    @Test
    fun `unit file values replace preset characteristics`() {
        val preset = BalanceUnitSources.preset
        val text = preset.joinToString(",", "[", "]") {
            """{"name":"${it.name}","speed":${it.speed},"health":${it.health + 1},"damage":${it.damage},"rangedStrength":${it.rangedStrength}}"""
        }
        val loaded = BalanceUnitSources.parse(text)
        assertEquals(5, loaded.size)
        assertEquals(preset.first().health + 1, loaded.first().health)
        assertNotEquals(preset, loaded)
    }

    /** Если обязательные войска отсутствуют, загрузчик должен сообщить об ошибке. */
    @Test(expected = IllegalArgumentException::class)
    fun `missing unit is reported instead of silently using preset`() {
        BalanceUnitSources.parse("[]")
    }
}
