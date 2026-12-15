package com.unciv.testing.integration.mapunit

import com.unciv.logic.map.MapUnit
import com.unciv.models.ruleset.Ruleset
import com.unciv.models.ruleset.unit.BaseUnit
import com.unciv.testing.integration.support.FakeArmyInfo
import com.unciv.testing.integration.support.FakeCivilizationInfo
import com.unciv.testing.integration.support.TestableMapUnit
import com.unciv.testing.integration.support.testModule
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module

/** Проверяет создание игрового юнита с подменой армии и правил через Koin. */
class MapUnitCreateCharTest {
    @Before
    fun setUp() {
        MapUnit.setTestingInstance(FakeCivilizationInfo())
        val fakeRuleset = Ruleset().apply {
            val warrior = BaseUnit().apply { name = "Warrior" }
            units["Warrior"] = warrior
        }
        startKoin {
            allowOverride(true)
            modules(
                module { single { fakeRuleset } },
                testModule
            )
        }
    }

    @After
    fun tearDown() {
        stopKoin()
    }

    /** У созданного без войск юнита нет населения армии. */
    @Test
    fun testCreate() {
        val unit = TestableMapUnit()
        assertEquals(0, unit.calculateArmyPopulation())
    }

    /** Конструктор сохраняет переданные имя и численность. */
    @Test
    fun testCreateWithAmountAndName() {
        val unit = object : MapUnit(1, "Warrior") {
            override fun createArmy() = FakeArmyInfo()
        }
        assertEquals("Warrior", unit.name)
        assertEquals(1, unit.amount)
    }

    /** Фиксирует начальные характеристики и отсутствие активного действия. */
    @Test
    fun characterize_emptyConstructor() {
        val unit = TestableMapUnit()
        assertEquals(100, unit.health)
        assertNull(unit.action)
        assertEquals(0, unit.attacksThisTurn)
        assertEquals(3.0f, unit.hero.currentFood, 0.01f)
        assertEquals(15.0f, unit.basicFoodCapacity, 0.01f)
        assertEquals(3, unit.morale)
        assertEquals(3, unit.luck)
        assertFalse(unit.isDestroyed)
        assertFalse(unit.isTransported)
        assertEquals(0, unit.amount)
    }

    /** Монстр получает базовое описание из правил и создаётся без приказов. */
    @Test
    fun characterize_createMonster() {
        val monster = object : MapUnit(1, "Warrior") {
            override fun createArmy() = FakeArmyInfo()
        }
        assertEquals("Warrior", monster.name)
        assertEquals(1, monster.amount)
        assertEquals(100, monster.health)
        assertEquals("Warrior", monster.baseUnit().name)
        assertEquals("[Warrior]", monster.displayName())
        assertFalse(monster.isFortified())
        assertFalse(monster.isSleeping())
        assertFalse(monster.isMoving())
        assertEquals(0, monster.calculateArmyPopulation())
    }
}
