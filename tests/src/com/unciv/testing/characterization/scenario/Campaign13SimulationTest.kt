package com.unciv.testing.characterization.scenario

import com.badlogic.gdx.files.FileHandle
import com.unciv.logic.GameStarter
import com.unciv.logic.MapSaver
import com.unciv.models.ruleset.unique.UniqueType
import com.unciv.models.simulation.SimulationRunner
import com.unciv.models.simulation.SimulationSetup
import com.unciv.pure.application.ai.AiMatchReport
import com.unciv.pure.application.scenario.TurnStop
import com.unciv.pure.domain.ai.AiPlayStyle
import com.unciv.testing.city.CityTestFixture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Две расстановки профилей с неизменными слотами, нациями и картой. */
class Campaign13SimulationTest {
    /** Проверяет исходную расстановку и отличает победу от достижения лимита. */
    @Test(timeout = 600000)
    fun campaign13ReportsRoundBoundariesAndStopReason() = runMatch(AiPlayStyle.EXPAND, AiPlayStyle.SCOUT)

    /** Меняет приоритеты местами, чтобы выявить преимущество стартовой позиции. */
    @Test(timeout = 600000)
    fun campaign13SwapsStyles() = runMatch(AiPlayStyle.SCOUT, AiPlayStyle.EXPAND)

    /** Сравниваем явные назначения профилей. Отчёт только наблюдает за партией. */
    private fun runMatch(first: AiPlayStyle, second: AiPlayStyle) {
        CityTestFixture().use {
            val file = FileHandle(
                listOf(".", "android/assets", "../android/assets")
                    .map { File(it, "maps/Campaign01-13") }.first { it.isFile }.canonicalFile
            )
            val slots = MapSaver.loadScenarioPlayerSlots(file)
            val parameters = MapSaver.loadMapParameters(file)
            val setup = SimulationSetup.twoAi(parameters.seed).apply {
                mapFile = file
                mapParameters.name = parameters.name
                gameParameters.noBarbarians = false
                gameParameters.victoryTypes.clear()
                gameParameters.victoryTypes.add("Domination")
                assertEquals(slots.size, gameParameters.players.size)
                gameParameters.players.forEachIndexed { index, player ->
                    player.scenarioSlotId = slots[index].id
                }
            }
            val game = GameStarter.startNewGame(setup) { }
            assertEquals(parameters.seed, game.tileMap.mapParameters.seed)
            val sides = game.civilizations.filter { it.isMajorCiv() }
            assertEquals(2, sides.size)
            assertTrue(sides.all { it.cities.size == 1 })
            assertEquals(listOf("Domination"), game.gameParameters.victoryTypes.toList())
            game.aiStyleOverrides = mapOf("China" to first, "Greece" to second)
            val report = AiMatchReport(game.aiStyleOverrides)
            assertEquals(report.styles.keys, sides.map { it.civName }.toSet())
            for (civ in sides) assertEquals(
                report.styles.getValue(civ.civName),
                com.unciv.logic.automation.AiStrategy.styleFor(civ)
            )
            game.aiMatchReport = report
            val root = file.file().parentFile.parentFile.parentFile.parentFile
            val output = File(root, "tests/build/reports/strategic-ai/Campaign13-${first.name}.txt")
            output.parentFile.mkdirs()
            val production = linkedMapOf<String, Int>()
            fun owners() = game.getCities().associate { it.id to it.ownerOrNull?.civName }
            var previous = owners()
            // Повторное взятие одного города не должно маскировать потерю другого.
            val observedCities = previous.keys.toMutableSet()
            var victory = false
            output.bufferedWriter().use { log ->
                fun observe(printState: Boolean) {
                    val current = owners()
                    if (previous != current) {
                        observedCities.addAll(current.keys)
                        val changed =
                                current.filter { (id, owner) -> id !in previous || previous[id] != owner }
                        log.appendLine("round=${game.turns} changed=$changed removed=${previous.keys - current.keys}")
                        previous = current
                    }
                    for (civ in sides) {
                        val other = sides.single { it !== civ }
                        val units = civ.getCivUnits().toList()
                        val military = units.filterNot { it.isCivilian() }
                        fun mark(event: String, condition: Boolean) {
                            if (condition) report.observe(civ.civName, event, game.turns)
                        }
                        mark("contact", civ.knows(other))
                        mark(
                            "visibleCity",
                            other.cities.any { it.getCenterTile() in civ.viewableTiles })
                        mark("fourMilitary", military.size >= 4)
                        mark("war", civ.isAtWarWith(other))
                        mark("secondCity", civ.cities.size >= 2)
                        mark("defeated", civ.isDefeated())
                        if (!printState) continue
                        val supplied = units.filterNot { it.isMonster }
                        val field = military.sumOf { unit ->
                            unit.army.getAllTroops().filterNotNull()
                                .sumOf { it.currentAmount.coerceAtLeast(0) }
                        }
                        val garrison = civ.cities.sumOf { city ->
                            city.garrisonInfo.getAllTroops().filterNotNull()
                                .sumOf { it.currentAmount.coerceAtLeast(0) }
                        }
                        val founders = units.count { it.hasUnique(UniqueType.FoundCity) }
                        val explored = game.tileMap.values.count { civ.hasExplored(it) }
                        log.appendLine(
                            "${game.turns} ${civ.civName} cities=${civ.cities.size} created=${civ.citiesCreated} pop=${civ.cities.sumOf { it.population.population }} gold=${civ.gold} income=${civ.statsForNextTurn.gold} food=${civ.cities.sumOf { it.population.foodStored }} resources=${
                                civ.getCivResourcesByName().filterValues { it != 0 }
                            } military=${military.size} founders=$founders nonMonster=${supplied.size} supplies=${supplied.map { it.hero.currentFood }} field=$field garrison=$garrison explored=$explored tech=${civ.tech.techsResearched.size} queue=${civ.cities.map { it.cityConstructions.currentConstructionFromQueue }}"
                        )
                    }
                }
                log.appendLine("seed=${game.tileMap.mapParameters.seed} owners=$previous styles=${report.styles}")
                observe(true)
                for (round in 1..500) {
                    val journal = SimulationRunner.run(game, round)
                    val stop = journal.outcome.stop
                    journal.battles.forEach(report::recordBattle)
                    for (choice in journal.production) {
                        val key = "${choice.owner}.${choice.selected}"
                        production[key] = (production[key] ?: 0) + 1
                    }
                    observe(round in listOf(1, 10, 25, 50, 100, 250, 500) || stop != TurnStop.LIMIT)
                    if (stop != TurnStop.LIMIT || round == 500) {
                        val summary =
                                "C13 stop=$stop round=${game.turns} winner=${journal.outcome.winner} type=${journal.outcome.victoryType} $report choices=$production"
                        log.appendLine(summary)
                        println(summary)
                    }
                    if (stop == TurnStop.VICTORY) {
                        assertEquals("Domination", journal.outcome.victoryType)
                        val winner = sides.single { it.civName == journal.outcome.winner }
                        assertTrue(sides.single { it !== winner }.cities.isEmpty())
                        assertEquals(observedCities, winner.cities.map { it.id }.toSet())
                        assertTrue(
                            "Победитель не захватывал города. $report",
                            report.count(winner.civName, "captured") > 0
                        )
                        victory = true
                        break
                    }
                    assertEquals(TurnStop.LIMIT, stop)
                    assertEquals(round, game.turns)
                    assertTrue(game.victoryWinner.isEmpty())
                }
            }
            for (name in report.styles.keys) {
                assertTrue(
                    "$name не основал новый город. $report",
                    report.count(name, "founded") > 0
                )
                for (event in listOf("secondCity", "contact", "war"))
                    assertTrue(
                        "Нет события $name.$event. $report",
                        report.firstRound(name, event) != null
                    )
            }
            assertTrue("Нет боёв между соперниками. $report", report.rivalBattles > 0)
            assertTrue(
                "Нет захватов городов. $report",
                report.styles.keys.any { report.count(it, "captured") > 0 })
            // Контрольная расстановка должна завершиться завоеванием независимо от имени победителя.
            if (first == AiPlayStyle.SCOUT) assertTrue(
                "К 500-му раунду нет победы Domination. $report",
                victory
            )
        }
    }
}
