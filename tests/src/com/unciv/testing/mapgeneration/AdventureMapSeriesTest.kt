package com.unciv.testing.mapgeneration

import com.unciv.logic.GameInfo
import com.unciv.logic.GameStarter
import com.unciv.logic.map.MapShape
import com.unciv.logic.map.MapSizeNew
import com.unciv.logic.map.MapType
import com.unciv.logic.map.RoadStatus
import com.unciv.logic.map.TileInfo
import com.unciv.logic.map.Visitability
import com.unciv.models.simulation.SimulationSetup
import com.unciv.pure.application.scenario.TurnStop
import com.unciv.pure.domain.city.CityFoundingRules
import com.unciv.testing.city.CityTestFixture
import org.junit.Assert.*
import org.junit.Test
import java.util.ArrayDeque

/** Проверяет итоговые миры через штатный запуск, включая размещение игроков и автоматические ходы. */
class AdventureMapSeriesTest {
    private val seeds = listOf(7L, 42L, 107L)

    private fun start(seed: Long, type: String, wrap: Boolean): GameInfo {
        val setup = SimulationSetup.twoAi(seed).apply {
            gameParameters.noBarbarians = false
            mapParameters.apply {
                noRuins = false
                this.type = type
                worldWrap = wrap
                if (wrap || isMountainZoneType()) {
                    shape = MapShape.rectangular
                    mapSize = MapSizeNew(36, 28)
                }
            }
        }
        return GameStarter.startNewGame(setup) { }
    }

    private fun snapshot(game: GameInfo) = game.tileMap.values.map { tile ->
        listOf(tile.position.cpy(), tile.baseTerrain, tile.terrainFeatures.toList(), tile.resource,
            tile.roadStatus, tile.improvement, tile.militaryUnit?.owner, tile.militaryUnit?.amount)
    }

    /** Обход по реальным переходам игры независим от числового графа планировщика. */
    private fun reachable(root: TileInfo, allowed: Set<TileInfo>): Set<TileInfo> {
        require(root in allowed)
        val seen = hashSetOf(root)
        val queue = ArrayDeque<TileInfo>()
        queue.add(root)
        while (queue.isNotEmpty()) for (next in queue.removeFirst().neighbors)
            if (next in allowed && seen.add(next)) queue.add(next)
        return seen
    }

    /** Повторяемость, доступ к деревням и свободная площадь проверяются на каждом типе отдельно. */
    @Test(timeout = 300000) fun layoutsRepeatAndPreserveRoutes() {
        CityTestFixture().use {
            for ((type, wrap) in listOf(MapType.pangaea to false, MapType.pangaea to true,
                MapType.mountainCross to false, MapType.mountainZones to false)) for (seed in seeds) {
                val label = "$type wrap=$wrap seed=$seed"
                val game = start(seed, type, wrap)
                val first = snapshot(game)
                val second = snapshot(start(seed, type, wrap))
                assertEquals(label, first.size, second.size)
                for (i in first.indices) assertEquals("$label клетка $i", first[i], second[i])
                val land = game.tileMap.values.filterTo(hashSetOf()) { it.isLand && !it.isImpassible() }
                val roads = game.tileMap.values.filterTo(hashSetOf()) { it.roadStatus == RoadStatus.Road }
                val villages = land.filter { it.improvement == CityFoundingRules.VILLAGE }
                val rewards = land.filter { it.visitable?.visitability == Visitability.takeable }
                val guards = land.mapNotNull { it.militaryUnit }.filter { it.civInfo.isBarbarian() }
                val zones = hashSetOf<TileInfo>()
                for (guard in guards) {
                    assertTrue("$label охрана без награды", guard.currentTile.neighbors.any { it in rewards })
                    for (tile in guard.protectedTiles.filter { it in land })
                        assertTrue("$label пересечение зон ${tile.position}", zones.add(tile))
                }
                val free = land - zones
                val metrics = "$label суша=${land.size} дороги=${roads.size} деревни=${villages.size} охрана=${guards.size} награды=${rewards.size} свободно=${free.size}"
                println(metrics)
                assertTrue(metrics, guards.isNotEmpty() && rewards.size > guards.size)
                assertTrue(metrics, roads.isNotEmpty() && free.containsAll(roads) && free.containsAll(villages))
                assertTrue(metrics, free.size * 100 >= land.size * 85)
                for (civ in game.civilizations.filter { it.isMajorCiv() }) {
                    val root = requireNotNull(civ.getCivUnits().map { it.currentTile }.firstOrNull { it in villages }) { "$metrics нет старта ${civ.civName}" }
                    val island = reachable(root, land)
                    val open = reachable(root, free)
                    assertEquals(metrics, island - zones, open)
                    assertTrue("$metrics нет доступной добычи ${civ.civName}", rewards.any { it in open })
                    val destinations = villages.filter { it in island && it !== root }
                    assertTrue("$metrics нет места для расширения ${civ.civName}", destinations.isNotEmpty())
                    assertTrue(metrics, root in roads && reachable(root, roads).containsAll(destinations))
                }
            }
        }
    }

    /** Наблюдаем события подбора и развитие обоих участников при включённой охране. */
    @Test(timeout = 300000) fun aiDevelopsOnGuardedMaps() {
        CityTestFixture().use {
            var expansions = 0
            for (seed in seeds) {
                val game = start(seed, MapType.pangaea, false)
                val participants = game.civilizations.filter { it.isMajorCiv() }
                assertEquals(2, participants.size)
                val explored = participants.associateWith { civ -> game.tileMap.values.count { civ.hasExplored(it) } }
                var collected = 0
                game.observePickups { collected++ }.use {
                    val stop = game.simulateUntil(50)
                    assertTrue("seed=$seed остановка $stop", stop == TurnStop.LIMIT || stop == TurnStop.VICTORY)
                }
                val metrics = "seed=$seed ход=${game.turns} подборы=$collected города=${participants.map { it.citiesCreated }}"
                println(metrics)
                assertTrue(metrics, collected > 0)
                for (civ in participants) {
                    assertTrue("$metrics ${civ.civName}", civ.citiesCreated >= 1)
                    assertTrue("$metrics ${civ.civName} нет разведки", game.tileMap.values.count { civ.hasExplored(it) } > explored.getValue(civ))
                    if (civ.citiesCreated > 1) expansions++
                }
            }
            assertTrue("Никто не основал второй город в трёх партиях", expansions > 0)
        }
    }
}
