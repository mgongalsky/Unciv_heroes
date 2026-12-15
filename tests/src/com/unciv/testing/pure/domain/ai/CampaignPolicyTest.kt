package com.unciv.testing.pure.domain.ai

import com.unciv.pure.domain.ai.CampaignPolicy
import org.junit.Assert.*
import org.junit.Test

/** Проверяет решения о походе без игрового мира. */
class CampaignPolicyTest {
    /** Действующий запрет нельзя обойти численным преимуществом. */
    @Test fun requiresPermissionAndReadyArmies() {
        assertFalse(CampaignPolicy.canStart(false, true, 5))
        assertFalse(CampaignPolicy.canStart(true, true, 0))
        assertFalse(CampaignPolicy.canStart(true, false, 1))
        assertTrue(CampaignPolicy.canStart(true, false, 2))
        assertTrue(CampaignPolicy.canStart(true, true, 1))
    }

    /** Подкрепление имеет смысл только при свободном месте и отсутствии близкой цели. */
    @Test fun avoidsUnnecessaryDetours() {
        assertTrue(CampaignPolicy.needsReinforcement(25, true, false))
        assertFalse(CampaignPolicy.needsReinforcement(25, false, false))
        assertFalse(CampaignPolicy.needsReinforcement(25, true, true))
        assertFalse(CampaignPolicy.needsReinforcement(50, true, false))
    }
}
