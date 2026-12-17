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
import com.unciv.pure.domain.visitable.PickupKind
import com.unciv.pure.domain.mapgeneration.AdventureRewards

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
        listOf(
            tile.position.cpy(),
            tile.baseTerrain,
            tile.terrainFeatures.toList(),
            tile.resource,
            tile.roadStatus,
            tile.improvement,
            tile.militaryUnit?.owner,
            tile.militaryUnit?.name,
            tile.militaryUnit?.amount
        )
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

    /** Проверяет реальные армии, награды и доступность поселений на каждой карте серии. */
    @Test(timeout = 300000)
    fun layoutsRepeatAndPreserveRoutes() {
        CityTestFixture().use {
            val types = setOf("Peasant", "Archer", "Spearman", "Swordsman", "Horseman")
            val kinds = setOf(
                PickupKind.Gold,
                PickupKind.Food,
                PickupKind.Production,
                PickupKind.Science
            )
            val observed = mutableSetOf<String>()
            val densityIssues = mutableListOf<String>()
            for ((type, wrap) in listOf(
                MapType.pangaea to false, MapType.pangaea to true,
                MapType.mountainCross to false, MapType.mountainZones to false
            )) for (seed in seeds) {
                val label = "$type wrap=$wrap seed=$seed"
                val game = start(seed, type, wrap)
                val first = snapshot(game)
                val second = snapshot(start(seed, type, wrap))
                assertEquals(label, first.size, second.size)
                for (i in first.indices) assertEquals("$label клетка $i", first[i], second[i])
                val land =
                        game.tileMap.values.filterTo(hashSetOf()) { it.isLand && !it.isImpassible() }
                val roads =
                        game.tileMap.values.filterTo(hashSetOf()) { it.roadStatus == RoadStatus.Road }
                val villages = land.filter { it.improvement == CityFoundingRules.VILLAGE }
                val rewards =
                        land.filterTo(hashSetOf()) { it.visitable?.visitability == Visitability.takeable }
                val guards = land.mapNotNull { it.militaryUnit }.filter { it.civInfo.isBarbarian() }
                val zones = hashSetOf<TileInfo>()
                val guardedKinds = mutableSetOf<PickupKind>()
                for (guard in guards) {
                    val stash = guard.currentTile.neighbors.filter { it in rewards }
                        .map { requireNotNull(PickupKind.fromImprovement(it.improvement)) }.toList()
                    assertTrue("$label охрана без награды", stash.size in 1..3)
                    assertEquals(label, stash.size, stash.distinct().size)
                    guardedKinds.addAll(stash)
                    val budget =
                            AdventureRewards.guardCount(stash) * game.ruleSet.units.getValue("Peasant").battleCost
                    val cost = game.ruleSet.units.getValue(guard.name).battleCost * guard.amount
                    assertTrue(
                        "$label ${guard.name} стоимость=$cost бюджет=$budget",
                        kotlin.math.abs(cost - budget) * 5 <= budget
                    )
                    assertTrue(
                        label,
                        guard.army.getAllTroops().filterNotNull().all { it.unitName == guard.name })
                    for (tile in guard.protectedTiles.filter { it in land })
                        assertTrue("$label пересечение зон ${tile.position}", zones.add(tile))
                }
                val free = land - zones
                val roster = guards.groupingBy { it.name }.eachCount()
                observed.addAll(roster.keys)
                val metrics =
                        "$label суша=${land.size} дороги=${roads.size} деревни=${villages.size} охрана=${guards.size} награды=${rewards.size} свободно=${free.size} состав=$roster"
                println(metrics)
                if (guards.size < 2 * villages.size) densityIssues.add(metrics)
                assertTrue(metrics, roster.size >= 3 && rewards.size > guards.size)
                assertEquals(metrics, kinds, guardedKinds)
                assertTrue(
                    metrics,
                    roads.isNotEmpty() && free.containsAll(roads) && free.containsAll(villages)
                )
                assertTrue(metrics, free.size * 100 >= land.size * 70)
                for (civ in game.civilizations.filter { it.isMajorCiv() }) {
                    val root = requireNotNull(civ.getCivUnits().map { it.currentTile }
                        .firstOrNull { it in villages }) { "$metrics нет старта ${civ.civName}" }
                    val island = reachable(root, land)
                    val open = reachable(root, free)
                    assertEquals(metrics, island - zones, open)
                    assertTrue(
                        "$metrics нет доступной добычи ${civ.civName}",
                        rewards.any { it in open })
                    val destinations = villages.filter { it in island && it !== root }
                    assertTrue(
                        "$metrics нет места для расширения ${civ.civName}",
                        destinations.isNotEmpty()
                    )
                    assertTrue(
                        metrics,
                        root in roads && reachable(root, roads).containsAll(destinations)
                    )
                }
            }
            assertEquals(types, observed)
            assertTrue(densityIssues.joinToString("\n"), densityIssues.isEmpty())
        }
    }

    @Test(timeout = 300000)
    fun aiDevelopsOnGuardedMaps() {
        CityTestFixture().use {
            val reports = mutableListOf<String>()
            var expansions = 0
            for (seed in seeds) {
                val game = start(seed, MapType.pangaea, false)
                val participants = game.civilizations.filter { it.isMajorCiv() }
                assertEquals(2, participants.size)
                val explored = participants.associateWith { civ ->
                    game.tileMap.values.count {
                        civ.hasExplored(it)
                    }
                }
                var collected = 0
                game.observePickups { collected++ }.use {
                    val stop = game.simulateUntil(50)
                    assertTrue(
                        "seed=$seed остановка $stop",
                        stop == TurnStop.LIMIT || stop == TurnStop.VICTORY
                    )
                }
                val metrics =
                        "seed=$seed ход=${game.turns} подборы=$collected города=${participants.map { it.citiesCreated }}"
                println(metrics)
                assertTrue(metrics, collected > 0)
                for (civ in participants) {
                    val sites =
                            game.tileMap.values.count { civ.hasExplored(it) && it.improvement == CityFoundingRules.VILLAGE && it.canBeSettled() }
                    val units = civ.getCivUnits().map { it.name }.toList()
                    reports.add("$metrics ${civ.civName} войска=$units доступных деревень=$sites")
                    assertTrue("$metrics ${civ.civName}", civ.citiesCreated >= 1)
                    assertTrue(
                        "$metrics ${civ.civName} нет разведки",
                        game.tileMap.values.count { civ.hasExplored(it) } > explored.getValue(civ))
                    if (civ.citiesCreated > 1) expansions++
                }
            }
            assertTrue(
                "Никто не основал второй город\n${reports.joinToString("\n")}",
                expansions > 0
            )
        }
    }
}
