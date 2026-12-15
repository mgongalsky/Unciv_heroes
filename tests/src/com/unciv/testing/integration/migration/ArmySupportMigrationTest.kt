package com.unciv.testing.integration.migration

import com.unciv.models.ruleset.unit.BaseUnit
import com.unciv.pure.domain.troop.Troop
import org.junit.Assert.assertEquals
import org.junit.Test

/** Проверяет восстановление бонуса поддержки без сброса потерь отряда. */
class ArmySupportMigrationTest {
    private fun restore(extra: String = ""): Troop = restoreSavedTroop(
        BaseUnit().apply {
            name = "Spearman"
            supportBonusPercent = 25
        },
        """{"slots":[{
            "unitName":"Spearman","amount":10,"speed":5,"damage":10,
            "maxHealth":40,"currentAmount":7,"currentHealth":31,"id":123,
            "formationHealthPercent":50,"formationDamageReductionPercent":60,
            "formation":{"current":17,"maximum":200}$extra
        }]}"""
    )

    @Test
    fun `old army gains support from rules without healing or rebuilding troops`() {
        val troop = restore()
        assertEquals(25, troop.supportBonusPercent)
        assertEquals(123, troop.id)
        assertEquals(10, troop.amount)
        assertEquals(7, troop.currentAmount)
        assertEquals(31, troop.currentHealth)
        assertEquals(10, troop.damage)
        assertEquals(17, troop.formation.current)
        assertEquals(200, troop.formation.maximum)
    }

    @Test
    fun `explicit saved support configuration is preserved`() {
        for (percent in listOf(0, 15, 25)) {
            assertEquals(percent, restore(",\"supportBonusPercent\":$percent").supportBonusPercent)
        }
    }
}
