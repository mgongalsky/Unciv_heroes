package com.unciv.testing.integration.migration

import com.unciv.models.ruleset.unit.BaseUnit
import com.unciv.pure.domain.battle.RangedShotProfile
import com.unciv.pure.domain.troop.Troop
import org.junit.Assert.*
import org.junit.Test

/** Проверяет перенос профиля стрельбы из правил и сохранение явно заданного профиля. */
class ArmyRangedShotMigrationTest {
    private fun restore(extra: String = ""): Troop = restoreSavedTroop(
        BaseUnit().apply {
            name = "Custom shooter"
            rangedStrength = 7
            rangedShot = RangedShotProfile(3, 20)
        },
        """{"slots":[{"unitName":"Custom shooter","amount":10,"speed":5,"damage":10,
            "maxHealth":40,"rangedStrength":7,"currentAmount":7,"currentHealth":31,"id":123,
            "supportBonusPercent":0,"formationHealthPercent":50,"formationDamageReductionPercent":60,
            "formation":{"current":17,"maximum":200}$extra}]}"""
    )

    @Test
    fun `old snapshot gains profile without changing combat state`() {
        val troop = restore()
        assertEquals(RangedShotProfile(3, 20), troop.rangedShot)
        assertEquals(123, troop.id)
        assertEquals(10, troop.amount)
        assertEquals(7, troop.currentAmount)
        assertEquals(31, troop.currentHealth)
        assertEquals(17, troop.formation.current)
        assertEquals(200, troop.formation.maximum)
    }

    @Test
    fun `explicit null remains disabled`() {
        assertNull(restore(",\"rangedShot\":null").rangedShot)
    }

    @Test
    fun `saved custom profile takes precedence over ruleset`() {
        assertEquals(RangedShotProfile(5, 10), restore(
            ",\"rangedShot\":{\"directShotRange\":5,\"indirectPenaltyPercent\":10}"
        ).rangedShot)
    }
}
