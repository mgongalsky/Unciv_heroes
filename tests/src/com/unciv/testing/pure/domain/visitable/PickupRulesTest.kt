package com.unciv.testing.pure.domain.visitable

import com.unciv.pure.domain.visitable.PickupKind
import com.unciv.pure.domain.visitable.PickupReward
import com.unciv.pure.domain.visitable.PickupRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Проверяет правила добычи без карты, DI и загрузки игровых данных. */
class PickupRulesTest {
    /** Распознаются точные имена добычи, обычные улучшения и пустые клетки пропускаются. */
    @Test
    fun onlyKnownPickupNamesAreRecognized() {
        val names = listOf("Gold", "Food", "Production", "Science", "Happiness")
        assertEquals(listOf(PickupKind.Gold, PickupKind.Food, PickupKind.Production,
            PickupKind.Science, PickupKind.Happiness), names.map { PickupKind.fromImprovement(it) })
        for (name in listOf(null, "", "gold", "Farm", "Citadel", "Holy site"))
            assertNull(PickupKind.fromImprovement(name))
    }

    /** Обычное золото не требует города или активной технологии. */
    @Test
    fun goldDoesNotRequireARecipientCity() {
        assertEquals(PickupReward(gold = 5), PickupRules.reward(PickupKind.Gold, false, false))
    }

    /** Еда пополняет одновременно городской запас и казну. */
    @Test
    fun foodAlsoGrantsGoldWhenACityExists() {
        assertEquals(PickupReward(gold = 20, food = 20), PickupRules.reward(PickupKind.Food, true, false))
    }

    /** Производство не меняет остальные запасы. */
    @Test
    fun productionGrantsFortyWorkOnly() {
        assertEquals(PickupReward(production = 40), PickupRules.reward(PickupKind.Production, true, true))
    }

    /** Без города у еды исчезает и дополнительная золотая награда. */
    @Test
    fun cityRewardsAreEmptyWithoutCities() {
        for (kind in listOf(PickupKind.Food, PickupKind.Production))
            assertEquals(PickupReward(), PickupRules.reward(kind, false, true))
    }

    /** Наука зачисляется только в активное исследование даже при отсутствии городов. */
    @Test
    fun scienceRequiresActiveResearch() {
        assertEquals(PickupReward(science = 30), PickupRules.reward(PickupKind.Science, false, true))
        assertEquals(PickupReward(), PickupRules.reward(PickupKind.Science, true, false))
    }

    /** Для счастья в исходной игре пока нет начисления. */
    @Test
    fun happinessHasNoReward() {
        assertEquals(PickupReward(), PickupRules.reward(PickupKind.Happiness, true, true))
    }
}
