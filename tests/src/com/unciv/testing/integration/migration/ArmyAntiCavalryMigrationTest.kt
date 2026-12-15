package com.unciv.testing.integration.migration

import com.unciv.models.ruleset.unit.BaseUnit
import com.unciv.pure.domain.troop.Troop
import org.junit.Assert.*
import org.junit.Test

/** Проверяет восстановление признака кавалерии и бонуса из правил для старых сохранений. */
class ArmyAntiCavalryMigrationTest {
    private fun restore(extra: String = ""): Troop = restoreSavedTroop(
        BaseUnit().apply {
            name = "Guard"
            unitType = "Mounted"
            antiCavalryDamageBonusPercent = 50
        },
        """{"slots":[{"unitName":"Guard","amount":10,"speed":7,"damage":20,
            "maxHealth":70,"currentAmount":7,"currentHealth":31,"id":123,
            "supportBonusPercent":0,"formationHealthPercent":10,"formationDamageReductionPercent":25,
            "formation":{"current":17,"maximum":70}$extra}]}"""
    )

    @Test
    fun missingPropertiesComeFromRulesetWithoutResettingCombatState() {
        val troop = restore()
        assertTrue(troop.isCavalry)
        assertEquals(50, troop.antiCavalryDamageBonusPercent)
        assertEquals(123, troop.id)
        assertEquals(10, troop.amount)
        assertEquals(7, troop.currentAmount)
        assertEquals(31, troop.currentHealth)
        assertEquals(17, troop.formation.current)
        assertEquals(70, troop.formation.maximum)
    }

    @Test
    fun explicitZeroAndFalseOverrideRuleset() {
        val troop = restore(",\"isCavalry\":false,\"antiCavalryDamageBonusPercent\":0")
        assertFalse(troop.isCavalry)
        assertEquals(0, troop.antiCavalryDamageBonusPercent)
    }

    @Test
    fun explicitCustomBonusOverridesRuleset() {
        val troop = restore(",\"isCavalry\":true,\"antiCavalryDamageBonusPercent\":35")
        assertTrue(troop.isCavalry)
        assertEquals(35, troop.antiCavalryDamageBonusPercent)
    }
}
