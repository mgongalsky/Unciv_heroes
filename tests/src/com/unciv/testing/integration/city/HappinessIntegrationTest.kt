package com.unciv.testing.integration.city

import com.unciv.json.json
import com.unciv.models.metadata.GameParameters
import com.unciv.models.ruleset.unique.Unique
import com.unciv.testing.city.CityTestFixture
import org.junit.Assert.*
import org.junit.Test

/** Проверяет общую настройку партии в условиях правил, экономике и сохранениях. */
class HappinessIntegrationTest {
    /** Старые партии отключают счастье, явно выбранный режим переживает копирование и запись. */
    @Test fun parametersRoundTrip() {
        val parameters = json().fromJson(GameParameters::class.java, "{}")
        assertFalse(parameters.happinessEnabled)
        parameters.happinessEnabled = true
        val copy = parameters.clone()
        parameters.happinessEnabled = false
        assertTrue(copy.happinessEnabled)
        assertTrue(json().fromJson(GameParameters::class.java, json().toJson(copy)).happinessEnabled)
    }

    /** Проверяет все три условия на одном и том же состоянии до и после включения. */
    @Test fun onlyEnabledConditionsApply() {
        CityTestFixture().use { fixture ->
            val civ = fixture.civilization
            val cases = listOf(
                -30 to "Rebel units may spawn <when below [-20] Happiness>",
                -12 to "[-50]% [Production] [in all cities] <when below [-10] Happiness>",
                -5 to "[-75]% growth [in all cities] <when between [-10] and [0] Happiness>",
                0 to "[+1 Gold] <while the empire is happy>"
            )
            for ((balance, text) in cases) {
                val unique = Unique(text)
                civ.happinessForNextTurn = balance
                fixture.game.gameParameters.happinessEnabled = false
                assertFalse(text, unique.conditionalsApply(civ))
                fixture.game.gameParameters.happinessEnabled = true
                assertTrue(text, unique.conditionalsApply(civ))
            }
        }
    }

    /** Сохранённый избыток не тратится, а ранее начатый золотой век завершается штатно. */
    @Test fun frozenProgressStillAllowsGoldenAgeToEnd() {
        CityTestFixture().use { fixture ->
            fixture.foundCity()
            val ages = fixture.civilization.goldenAges
            val stored = ages.happinessRequiredForNextGoldenAge() + 1
            ages.storedHappiness = stored
            ages.turnsLeftForCurrentGoldenAge = 1
            ages.endTurn(15)
            ages.endTurn(15)
            assertFalse(ages.isGoldenAge())
            assertEquals(stored, ages.storedHappiness)
            fixture.game.gameParameters.happinessEnabled = true
            ages.endTurn(0)
            assertTrue(ages.isGoldenAge())
            assertEquals(1, ages.storedHappiness)
        }
    }

    /** Золотой век от события начинается без счастья и не расходует сохранённые очки. */
    @Test
    fun eventGoldenAgeStillRuns() {
        CityTestFixture().use { fixture ->
            fixture.foundCity()
            val civ = fixture.civilization
            val ages = civ.goldenAges
            ages.storedHappiness = 19
            ages.enterGoldenAge(10)
            val duration = ages.turnsLeftForCurrentGoldenAge
            assertTrue(duration > 0)
            assertFalse(civ.popupAlerts.any { it.type == com.unciv.logic.civilization.AlertType.GoldenAge })
            ages.endTurn(20)
            assertEquals(duration - 1, ages.turnsLeftForCurrentGoldenAge)
            assertEquals(19, ages.storedHappiness)
        }
    }

    /** Таймер из старой партии снимается до обработки отложенных восстаний. */
    @Test
    fun obsoleteRevoltCountdownIsCancelled() {
        CityTestFixture().use { fixture ->
            fixture.foundCity()
            val civ = fixture.civilization
            val flag = com.unciv.logic.civilization.CivFlags.RevoltSpawning.name
            civ.addFlag(flag, 2)
            civ.startTurn()
            assertFalse(civ.hasFlag(flag))
        }
    }
}
