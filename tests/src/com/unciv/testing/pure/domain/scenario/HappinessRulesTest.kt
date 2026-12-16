package com.unciv.testing.pure.domain.scenario

import com.unciv.pure.domain.scenario.HappinessRules
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Проверяет разницу между отсутствием механики и нулевым балансом. */
class HappinessRulesTest {
    /** При любом сохранённом значении выключены как бонусы, так и штрафы. */
    @Test fun disabledSkipsAllEffects() {
        val rules = HappinessRules.Disabled
        for (value in listOf(-30, -10, -1, 0, 20)) {
            assertFalse(rules.isHappy(value.toFloat()))
            assertFalse(rules.below(value, -10))
            assertFalse(rules.between(value, -10, 0))
            assertTrue(rules.allowsAbove(value, 25))
        }
    }

    /** Граница между сильным и обычным недовольством принадлежит только второму диапазону. */
    @Test fun enabledKeepsOriginalBoundaries() {
        val rules = HappinessRules.Enabled
        assertTrue(rules.below(-11, -10))
        assertFalse(rules.below(-10, -10))
        assertTrue(rules.between(-10, -10, 0))
        assertFalse(rules.between(0, -10, 0))
        assertTrue(rules.isHappy(0f))
        assertFalse(rules.isHappy(-0.5f))
    }

    /** Включённый порог расширения требует строгого превышения. */
    @Test fun enabledRequiresSurplus() {
        assertFalse(HappinessRules.Enabled.allowsAbove(6, 6))
        assertTrue(HappinessRules.Enabled.allowsAbove(7, 6))
    }
}
