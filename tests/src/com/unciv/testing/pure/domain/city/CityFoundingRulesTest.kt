package com.unciv.testing.pure.domain.city

import com.unciv.pure.domain.city.CityFoundingRules
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Проверки места основания без загрузки карты и правил движка. */
class CityFoundingRulesTest {
    /** Только малая деревня подходит для основания на доступной суше. */
    @Test
    fun requiresSmallVillage() {
        assertTrue(CityFoundingRules.allowsSite("Small village", false, false))
        for (other in listOf(null, "", "Village City center", "City center", "Farm"))
            assertFalse(CityFoundingRules.allowsSite(other, false, false))
    }

    /** Даже при наличии деревни вода и непроходимая местность исключаются. */
    @Test
    fun rejectsInaccessibleVillage() {
        assertFalse(CityFoundingRules.allowsSite("Small village", true, false))
        assertFalse(CityFoundingRules.allowsSite("Small village", false, true))
    }
}
