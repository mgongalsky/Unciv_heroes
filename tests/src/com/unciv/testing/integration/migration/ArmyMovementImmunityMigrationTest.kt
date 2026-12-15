package com.unciv.testing.integration.migration

import com.unciv.models.ruleset.unit.BaseUnit
import com.unciv.pure.domain.troop.Troop
import org.junit.Assert.*
import org.junit.Test

/** Проверяет восстановление иммунитета к штрафу за движение и приоритет сохранённого значения. */
class ArmyMovementImmunityMigrationTest {
    private fun restore(extra: String = ""): Troop = restoreSavedTroop(
        BaseUnit().apply {
            name = "Rider"
            ignoresMovementFormationPenalty = true
        },
        """{"slots":[{"unitName":"Rider","amount":10,"speed":7,"damage":20,
            "maxHealth":70,"currentAmount":7,"currentHealth":31,"id":123,
            "supportBonusPercent":0,"formationHealthPercent":10,"formationDamageReductionPercent":25,
            "formation":{"current":17,"maximum":70}$extra}]}"""
    )

    @Test
    fun `old save gains immunity without resetting damaged formation or health`() {
        val troop = restore()
        assertTrue(troop.ignoresMovementFormationPenalty)
        assertEquals(123, troop.id)
        assertEquals(7, troop.currentAmount)
        assertEquals(31, troop.currentHealth)
        assertEquals(17, troop.formation.current)
        assertEquals(70, troop.formation.maximum)
    }

    @Test
    fun `explicit saved false takes precedence over current ruleset`() {
        assertFalse(restore(",\"ignoresMovementFormationPenalty\":false").ignoresMovementFormationPenalty)
    }

    @Test
    fun `explicit saved true remains enabled`() {
        assertTrue(restore(",\"ignoresMovementFormationPenalty\":true").ignoresMovementFormationPenalty)
    }
}
