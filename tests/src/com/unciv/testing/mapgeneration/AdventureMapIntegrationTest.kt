package com.unciv.testing.mapgeneration

import com.unciv.logic.GameInfo
import com.unciv.logic.GameStarter
import com.unciv.logic.UncivFiles
import com.unciv.logic.map.RoadStatus
import com.unciv.logic.map.Visitability
import com.unciv.models.simulation.SimulationSetup
import com.unciv.pure.domain.city.CityFoundingRules
import com.unciv.testing.city.CityTestFixture
import org.junit.Assert.*
import org.junit.Test

/** Проверяет готовую партию с игровыми правилами, без экрана и записи настроек. */
class AdventureMapIntegrationTest {
    private fun start(seed: Long, peaceful: Boolean = false): GameInfo {
        val setup = SimulationSetup.twoAi(seed).apply {
            gameParameters.noBarbarians = peaceful
            mapParameters.noRuins = false
        }
        return GameStarter.startNewGame(setup) { }
    }

    private fun snapshot(game: GameInfo) =
            game.tileMap.values.sortedWith(compareBy({ it.position.x }, { it.position.y }))
                .map { tile ->
                    val guard = tile.militaryUnit?.takeIf { it.civInfo.isBarbarian() }
                    listOf(
                        tile.position.cpy(),
                        tile.improvement,
                        tile.visitable?.visitability == Visitability.takeable,
                        tile.roadStatus,
                        guard?.id,
                        guard?.owner,
                        guard?.isMonster,
                        guard?.name,
                        guard?.amount,
                        guard?.army?.getAllTroops()?.map { it?.unitName to it?.currentAmount })
                }

    /** Владелец определяет набор нейтральных армий независимо от флага, общего с обычными героями. */
    @Test(timeout = 120000)
    fun generatedWorldSurvivesSave() {
        CityTestFixture().use {
            val game = start(42L)
            val tiles = game.tileMap.values
            assertTrue("Нет дорог", tiles.any { it.roadStatus == RoadStatus.Road })
            assertTrue(
                "Нет добычи",
                tiles.any { it.visitable?.visitability == Visitability.takeable })
            val guards = tiles.mapNotNull { it.militaryUnit }
                .filter { it.civInfo.isBarbarian() || it.amount > 0 }
            assertTrue("Нет охраны", guards.isNotEmpty())
            val units = game.civilizations.flatMap { it.getCivUnits().toList() }
            assertEquals(units.size, units.map { it.id }.distinct().size)
            for (guard in guards) {
                assertTrue("Неверный владелец ${guard.owner}", guard.civInfo.isBarbarian())
                assertTrue("Неверный тип охраны ${guard.name}", guard.isMonster && guard.amount > 0)
                assertTrue("Охрана не зарегистрирована", guard in units)
                assertEquals(
                    guard.amount,
                    guard.army.getAllTroops().sumOf { it?.currentAmount ?: 0 })
                assertTrue(
                    "Нет добычи у ${guard.currentTile.position}",
                    guard.currentTile.neighbors.any { it.visitable?.visitability == Visitability.takeable })
                assertTrue(
                    "Перекрыта дорога или деревня",
                    guard.protectedTiles.none { it.roadStatus != RoadStatus.None || it.improvement == CityFoundingRules.VILLAGE })
            }
            val loaded =
                    UncivFiles.gameInfoFromString(UncivFiles.gameInfoToString(game.clone(), true))
            val before = snapshot(game)
            val after = snapshot(loaded)
            assertEquals(before.size, after.size)
            for (index in before.indices) assertEquals("Клетка $index", before[index], after[index])
            for (guard in guards) {
                val restored =
                        requireNotNull(loaded.tileMap[guard.currentTile.position].militaryUnit)
                assertTrue(restored.currentTile.neighbors.all { it in restored.protectedTiles })
            }
        }
    }

    /** Без варваров остаются обычные герои, дороги и находки, но нет ни одной группы охраны. */
    @Test(timeout = 120000)
    fun peacefulMapHasNoGuards() {
        CityTestFixture().use {
            val game = start(42L, peaceful = true)
            val units = game.tileMap.values.mapNotNull { it.militaryUnit }
            assertTrue("Нет стартовых героев", units.isNotEmpty())
            assertTrue(
                "Появилась охрана",
                units.all { it.amount == 0 && !it.civInfo.isBarbarian() })
            assertTrue("Нет дорог", game.tileMap.values.any { it.roadStatus == RoadStatus.Road })
            assertTrue(
                "Нет добычи",
                game.tileMap.values.any { it.visitable?.visitability == Visitability.takeable })
        }
    }
}
