package com.unciv.testing.characterization.scenario

import com.badlogic.gdx.Gdx
import com.unciv.UncivGame
import com.unciv.logic.GameStarter
import com.unciv.logic.civilization.PlayerType
import com.unciv.logic.map.MapSize
import com.unciv.logic.map.MapSizeNew
import com.unciv.models.metadata.GameSetupInfo
import com.unciv.models.metadata.Player
import com.unciv.models.simulation.Simulation
import com.unciv.models.simulation.SimulationStep
import com.unciv.pure.application.scenario.TurnStop
import com.unciv.testing.city.CityTestFixture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Исходные контракты отчёта и запуска автоматической партии на сгенерированной карте. */
@OptIn(kotlin.time.ExperimentalTime::class)
class SimulationFlowTest {
    /** Остановка по лимиту учитывается отдельно и не снижает долю побед в завершённых партиях. */
    @Test
    fun roundLimitIsReportedSeparatelyFromCompletedGames() {
        CityTestFixture().use { fixture ->
            val game = fixture.game
            val simulation = Simulation(game)
            val limit = SimulationStep(game, TurnStop.LIMIT)
            simulation.add(limit)
            simulation.getStats()
            assertTrue(simulation.toString().contains("Win rate: n/a"))
            val victory = game.ruleSet.victories.keys.first()
            assertTrue(game.recordVictory("Rome", victory))
            val result = SimulationStep(game, TurnStop.VICTORY)
            simulation.add(result)
            simulation.getStats()
            assertNull(limit.winner)
            assertNull(limit.victoryType)
            assertEquals(game.victoryWinner, result.winner)
            assertEquals(game.victoryType, result.victoryType)
            assertEquals(1, simulation.winRate.getValue("Rome").value)
            val report = simulation.toString()
            assertTrue(report.contains("Simulations: 2, completed: 1"))
            assertTrue(report.contains("LIMIT: 1"))
            assertTrue(report.contains("VICTORY: 1"))
            assertTrue(report.contains("100% win rate among completed games"))
            assertFalse(report.contains("Draw"))
        }
    }

    /** Повторный расчёт сохраняет число побед и весь отчёт, включая тип победы. */
    @Test
    fun repeatedStatisticsCountEachVictoryOnce() {
        CityTestFixture().use { fixture ->
            val game = fixture.game
            val simulation = Simulation(game)
            assertTrue(game.recordVictory("Rome", game.ruleSet.victories.keys.first()))
            simulation.add(SimulationStep(game, TurnStop.VICTORY))
            simulation.getStats()
            val initial = simulation.toString()
            assertEquals(1, simulation.winRate.getValue("Rome").value)
            simulation.getStats()
            assertEquals(1, simulation.steps.size)
            assertEquals(1, simulation.winRate.getValue("Rome").value)
            assertEquals(initial, simulation.toString())
            assertTrue(initial.contains("100% win rate among completed games"))
        }
    }

    /** Два ИИ создают столицы и продолжают действовать оставшимися войсками без экрана и ввода. */
    @Test(timeout = 120000)
    fun generatedMapRunsTwoAiParticipantsWithoutInput() {
        CityTestFixture().use {
            val originalInput = Gdx.input
            try {
                Gdx.input = null
                val game = GameStarter.startNewGame(generatedSetup()) { }
                game.gameParameters.victoryTypes.clear()
                val participants = game.civilizations.filter { civ -> civ.isMajorCiv() }
                assertEquals(
                    setOf("China", "Greece"),
                    participants.map { civ -> civ.civName }.toSet()
                )
                assertEquals(2, participants.size)
                assertTrue(participants.all { civ -> civ.playerType == PlayerType.AI })
                assertTrue(participants.none { civ -> civ.isDefeated() })
                assertEquals(42L, game.tileMap.mapParameters.seed)
                assertNull(UncivGame.Current.gameInfo)
                assertFalse(game.simulateUntilWin)
                val originalUnits =
                        participants.associate { civ -> civ.civName to civ.getCivUnits().toList() }
                val ids = mutableSetOf<Int>()
                for (civ in participants) {
                    val units = originalUnits.getValue(civ.civName)
                    assertEquals(2, units.size)
                    assertTrue(civ.cities.isEmpty())
                    for (unit in units) {
                        assertEquals("Warrior", unit.name)
                        assertTrue(unit.isMonster)
                        assertFalse(unit.isCivilian())
                        assertTrue(unit.hasUnique(com.unciv.models.ruleset.unique.UniqueType.FoundCity))
                        assertTrue(ids.add(unit.id))
                    }
                }
                fun positions() = participants.associate { civ ->
                    civ.civName to civ.getCivUnits()
                        .associate { unit -> unit.id to unit.currentTile.position.cpy() }
                }

                val adapter = com.unciv.logic.WorldCommandAdapter(game)
                val initialRevision = adapter.stamp.revision
                var previous = positions()
                val moved = mutableSetOf<String>()
                println("M6-B start=$previous")
                for (round in 1..2) {
                    val result = SimulationStep(game, game.simulateUntil(round))
                    val current = positions()
                    for ((owner, units) in current) {
                        if (units.any { (id, position) ->
                                    val before = previous.getValue(owner)[id]
                                    before != null && before != position
                                }) moved.add(owner)
                    }
                    previous = current
                    println("M6-B seed=${game.tileMap.mapParameters.seed} round=${result.turns} stop=${result.stop} winner=${result.winner} commands=${adapter.stamp.revision - initialRevision} positions=$current")
                    assertEquals(TurnStop.LIMIT, result.stop)
                    assertEquals(round, result.turns)
                    assertEquals(game.turns, result.turns)
                    assertNull(result.winner)
                    assertNull(result.victoryType)
                    assertFalse(game.simulateUntilWin)
                    for (civ in participants) {
                        val original = originalUnits.getValue(civ.civName)
                        assertEquals(civ.civName, 1, civ.cities.size)
                        assertEquals(1, civ.citiesCreated)
                        assertTrue(civ.cities.single().isOriginalCapital)
                        assertEquals(1, original.count { unit -> unit.isDestroyed })
                        assertTrue(
                            civ.getCivUnits().any { unit -> unit in original && !unit.isDestroyed })
                        assertFalse(civ.isDefeated())
                        println(
                            "M6-B ${civ.civName} cities=${civ.cities.size} units=${
                                civ.getCivUnits().count()
                            } gold=${civ.gold}"
                        )
                    }
                }
                assertTrue(adapter.stamp.revision >= initialRevision + 2L)
                assertEquals(setOf("China", "Greece"), moved)
                assertNull(UncivGame.Current.gameInfo)
                assertNull(Gdx.input)
            } finally {
                Gdx.input = originalInput
            }
        }
    }

    /** Использует те же начальные условия, что и консольный запуск без аргументов. */
    private fun generatedSetup() = com.unciv.models.simulation.SimulationSetup.twoAi()

    /** Проверяет длительную партию ИИ с действующими условиями победы и абсолютной границей раундов. */
    @Test(timeout = 240000)
    fun generatedAiGameReportsVictoryOrRoundLimitWithoutGraphics() {
        CityTestFixture().use {
            val originalInput = Gdx.input
            try {
                Gdx.input = null
                val game = GameStarter.startNewGame(generatedSetup()) { }
                assertTrue(
                    "Для полной партии нужны условия победы",
                    game.gameParameters.victoryTypes.isNotEmpty()
                )
                val participants = game.civilizations.filter { civ -> civ.isMajorCiv() }
                assertEquals(
                    setOf("China", "Greece"),
                    participants.map { civ -> civ.civName }.toSet()
                )
                assertTrue(participants.all { civ -> civ.playerType == PlayerType.AI })
                val adapter = com.unciv.logic.WorldCommandAdapter(game)
                val initialRevision = adapter.stamp.revision
                val limit = 100
                println("M6-B full seed=${game.tileMap.mapParameters.seed} victories=${game.gameParameters.victoryTypes} limit=$limit")
                val result = try {
                    SimulationStep(game, game.simulateUntil(limit))
                } finally {
                    println("M6-B full round=${game.turns} player=${game.currentPlayer} commands=${adapter.stamp.revision - initialRevision} winner=${game.victoryWinner} type=${game.victoryType}")
                    for (civ in participants) {
                        println(
                            "M6-B full ${civ.civName} founded=${civ.citiesCreated} cities=${civ.cities.size} units=${
                                civ.getCivUnits().count()
                            } gold=${civ.gold} defeated=${civ.isDefeated()}"
                        )
                    }
                }
                println("M6-B full stop=${result.stop} turns=${result.turns} winner=${result.winner} victory=${result.victoryType}")
                assertEquals(game.turns, result.turns)
                assertEquals(game.currentPlayer, result.currentPlayer)
                assertTrue(result.turns in 0..limit)
                assertTrue(participants.all { civ -> civ.citiesCreated >= 1 })
                assertTrue(adapter.stamp.revision > initialRevision + 2L)
                when (result.stop) {
                    TurnStop.VICTORY -> {
                        assertTrue(game.victoryWinner.isNotBlank())
                        assertTrue(game.victoryType.isNotBlank())
                        assertTrue(participants.any { civ -> civ.civName == game.victoryWinner })
                        assertEquals(game.victoryWinner, result.winner)
                        assertEquals(game.victoryType, result.victoryType)
                    }

                    TurnStop.LIMIT -> {
                        assertEquals(limit, result.turns)
                        assertTrue(game.victoryWinner.isEmpty())
                        assertNull(result.winner)
                        assertNull(result.victoryType)
                    }

                    else -> error("Неожиданная остановка автоматической партии ${result.stop}")
                }
                assertFalse(game.simulateUntilWin)
                assertNull(UncivGame.Current.gameInfo)
                assertNull(Gdx.input)
            } finally {
                Gdx.input = originalInput
            }
        }
    }

    /** Первый контакт активного ИИ создаёт взаимную дипломатию без записи настроек обучения. */
    @Test
    fun firstContactBetweenAiParticipantsDoesNotSaveTutorialProgress() {
        CityTestFixture().use { fixture ->
            val first = fixture.civilization
            first.playerType = PlayerType.AI
            val second = com.unciv.testing.pure.fakes.FakeCivilizationInfo().apply {
                civName = "Greece"
                nation = fixture.ruleset.nations.getValue(civName)
                gameInfo = fixture.game
                playerType = PlayerType.AI
                tech.techsResearched.addAll(first.tech.techsResearched)
            }
            fixture.game.civilizations.add(second)
            second.setTransients()
            assertFalse(first.knows(second))
            assertFalse(second.knows(first))
            first.makeCivilizationsMeet(second)
            assertTrue(first.knows(second))
            assertTrue(second.knows(first))
            assertFalse(first.isAtWarWith(second))
            assertFalse(second.isAtWarWith(first))
        }
    }

    /** Длительность предложений обеих сторон определяется скоростью их мира без открытой партии. */
    @Test
    fun tradeOffersUseParticipantGameSpeedWithoutAnOpenWorld() {
        CityTestFixture().use { fixture ->
            val first = fixture.civilization
            first.playerType = PlayerType.AI
            val second = com.unciv.testing.pure.fakes.FakeCivilizationInfo().apply {
                civName = "Greece"
                nation = fixture.ruleset.nations.getValue(civName)
                gameInfo = fixture.game
                playerType = PlayerType.AI
                tech.techsResearched.addAll(first.tech.techsResearched)
            }
            fixture.game.civilizations.add(second)
            second.setTransients()
            first.makeCivilizationsMeet(second)
            assertNull(UncivGame.Current.gameInfo)
            first.addGold(50)
            second.addGold(50)
            first.statsForNextTurn.gold = 5f
            second.statsForNextTurn.gold = 7f
            val trade = com.unciv.logic.trade.TradeLogic(first, second)
            for (offers in listOf(trade.ourAvailableOffers, trade.theirAvailableOffers)) {
                val immediate = offers.single { it.type == com.unciv.logic.trade.TradeType.Gold }
                val recurring =
                        offers.single { it.type == com.unciv.logic.trade.TradeType.Gold_Per_Turn }
                assertEquals(-1, immediate.duration)
                assertEquals(fixture.game.speed.dealDuration, recurring.duration)
            }
            assertNull(UncivGame.Current.gameInfo)
        }
    }

    /** Копия и загруженное сохранение продолжают поток с одной позиции без общего изменяемого состояния. */
    @Test(timeout = 120000)
    fun decisionStreamSurvivesWorldCopyAndSave() {
        CityTestFixture().use {
            val game = GameStarter.startNewGame(generatedSetup()) { }
            val stream = game.decisionRandom
            assertEquals(42L, stream.seed)
            repeat(11) { stream.nextInt(53) }
            val position = stream.position
            val copy = game.clone().apply { setTransients() }
            assertEquals(position, copy.decisionRandom.position)
            val data = com.unciv.logic.UncivFiles.gameInfoToString(game.clone(), true)
            val loaded = com.unciv.logic.UncivFiles.gameInfoFromString(data)
            assertEquals(stream.seed, loaded.decisionRandom.seed)
            assertEquals(position, loaded.decisionRandom.position)
            val expected = List(12) { stream.nextLong() }
            assertEquals(position, copy.decisionRandom.position)
            assertEquals(position, loaded.decisionRandom.position)
            assertEquals(expected, List(12) { copy.decisionRandom.nextLong() })
            assertEquals(position, loaded.decisionRandom.position)
            assertEquals(expected, List(12) { loaded.decisionRandom.nextLong() })
            assertEquals(stream.position, loaded.decisionRandom.position)
        }
    }

    /** Два независимых запуска с одинаковым seed сравниваются до первого отличающегося раунда. */
    @Test(timeout = 300000)
    fun generatedGamesRepeatMapAndAiDecisionsRoundByRound() {
        CityTestFixture().use {
            val originalInput = Gdx.input
            try {
                Gdx.input = null
                val first = GameStarter.startNewGame(generatedSetup()) { }
                val second = GameStarter.startNewGame(generatedSetup()) { }
                assertTrue(first !== second)
                assertTrue(first.tileMap !== second.tileMap)
                assertTrue(first.decisionRandom !== second.decisionRandom)
                fun terrain(game: com.unciv.logic.GameInfo) =
                        game.tileMap.values.associate { tile ->
                            tile.position.cpy() to listOf(
                                tile.baseTerrain,
                                tile.terrainFeatures.toList(),
                                tile.resource,
                                tile.improvement
                            )
                        }

                val firstMap = terrain(first)
                val secondMap = terrain(second)
                assertEquals(firstMap.keys, secondMap.keys)
                for ((position, tile) in firstMap) {
                    assertEquals(
                        "Различие карты на клетке $position",
                        tile,
                        secondMap.getValue(position)
                    )
                }
                fun state(game: com.unciv.logic.GameInfo) = buildList<String> {
                    add("round=${game.turns} player=${game.currentPlayer} winner=${game.victoryWinner} type=${game.victoryType}")
                    add(
                        "rng=${game.decisionRandom.position} commands=${
                            com.unciv.logic.WorldCommandAdapter(
                                game
                            ).stamp.revision
                        }"
                    )
                    for (civ in game.civilizations.sortedBy { it.civName }) {
                        add("${civ.civName} gold=${civ.gold} tech=${civ.tech.techsResearched.sorted()}")
                        for (city in civ.cities.sortedBy { it.name }) {
                            add("${city.name} ${city.location} population=${city.population.population} production=${city.cityConstructions.currentConstructionFromQueue}")
                        }
                        for (unit in civ.getCivUnits().sortedBy { it.id }) {
                            add("${unit.id} ${unit.name} ${unit.currentTile.position} movement=${unit.currentMovement} health=${unit.health} action=${unit.action}")
                        }
                    }
                }
                assertEquals("Начальное состояние", state(first), state(second))
                for (round in 1..100) {
                    val firstStop = first.simulateUntil(round)
                    val secondStop = second.simulateUntil(round)
                    assertEquals("Причина остановки в раунде $round", firstStop, secondStop)
                    val expected = state(first)
                    val actual = state(second)
                    assertEquals(
                        "Число записей состояния в раунде $round",
                        expected.size,
                        actual.size
                    )
                    for (index in expected.indices) {
                        assertEquals("Раунд $round, запись $index", expected[index], actual[index])
                    }
                    if (firstStop == TurnStop.VICTORY) break
                    assertEquals(TurnStop.LIMIT, firstStop)
                    assertEquals(round, first.turns)
                }
                println(
                    "M6-B repeat rounds=${first.turns} commands=${
                        com.unciv.logic.WorldCommandAdapter(
                            first
                        ).stamp.revision
                    } rng=${first.decisionRandom.position} winner=${first.victoryWinner}"
                )
                assertNull(UncivGame.Current.gameInfo)
            } finally {
                Gdx.input = originalInput
            }
        }
    }

    /** Непрерывное исполнение и остановки на границах раундов должны сохранять один результат. */
    @Test(timeout = 300000)
    fun continuousAndResumedRunsAgreeAcrossFreshFixtures() {
        val oldInput = Gdx.input
        try {
            Gdx.input = null
            fun run(label: String, boundaries: List<Int>): List<String> = CityTestFixture().use {
                val game = GameStarter.startNewGame(generatedSetup()) { }
                val commands = com.unciv.logic.WorldCommandAdapter(game)
                val records = mutableListOf<String>()
                fun snapshot() {
                    records.add("round=${game.turns} current=${game.currentPlayer} winner=${game.victoryWinner} type=${game.victoryType}")
                    records.add("commands=${commands.stamp.revision} rng=${game.decisionRandom.position}")
                    for (civ in game.civilizations.sortedBy { it.civName }) {
                        records.add("${civ.civName} gold=${civ.gold} tech=${civ.tech.techsResearched.sorted()}")
                        for (city in civ.cities.sortedBy { it.name }) {
                            records.add("${city.name} ${city.location} population=${city.population.population} production=${city.cityConstructions.currentConstructionFromQueue}")
                        }
                        for (unit in civ.getCivUnits().sortedBy { it.id }) {
                            records.add("${unit.id} ${unit.name} ${unit.currentTile.position} movement=${unit.currentMovement} health=${unit.health} action=${unit.action}")
                        }
                    }
                }
                snapshot()
                println("M6-B $label initial=$records")
                for (boundary in boundaries) {
                    val stop = game.simulateUntil(boundary)
                    if (stop == TurnStop.VICTORY) break
                    assertEquals(TurnStop.LIMIT, stop)
                    assertEquals(boundary, game.turns)
                }
                snapshot()
                println("M6-B $label round=${game.turns} commands=${commands.stamp.revision} rng=${game.decisionRandom.position} winner=${game.victoryWinner}")
                records
            }

            val direct = run("direct", listOf(100))
            val repeated = run("direct-repeat", listOf(100))
            val resumed = run("resumed", (1..100).toList())
            fun compare(label: String, actual: List<String>) {
                for (index in 0 until minOf(direct.size, actual.size)) {
                    assertEquals("$label, запись $index", direct[index], actual[index])
                }
                assertEquals("$label, число записей", direct.size, actual.size)
            }
            compare("Повтор непрерывной партии", repeated)
            compare("Продолжение по раундам", resumed)
        } finally {
            Gdx.input = oldInput
        }
    }

    /** Сравнивает карту и каждый снимок, включая победу до завершения очередного раунда. */
    @Test(timeout = 300000)
    fun freshFixturesRepeatTerrainAndEveryRound() {
        val previousInput = Gdx.input
        try {
            Gdx.input = null
            val baseline = mutableListOf<List<String>>()
            repeat(2) { attempt ->
                CityTestFixture().use {
                    val game = GameStarter.startNewGame(generatedSetup()) { }
                    val adapter = com.unciv.logic.WorldCommandAdapter(game)
                    var observed = 0
                    fun verify(label: String, values: List<String>) {
                        val index = observed++
                        if (attempt == 0) {
                            baseline.add(values)
                            return
                        }
                        assertTrue("$label отсутствует в первом прогоне", index < baseline.size)
                        val expected = baseline[index]
                        for (i in 0 until minOf(expected.size, values.size)) {
                            assertEquals("$label, запись $i", expected[i], values[i])
                        }
                        assertEquals("$label, число записей", expected.size, values.size)
                    }

                    val tiles = game.tileMap.values.sortedWith(
                        compareBy(
                            { it.position.x },
                            { it.position.y })
                    )
                    verify("Карта", tiles.map { tile ->
                        "${tile.position} ${tile.baseTerrain} ${tile.terrainFeatures} ${tile.resource} ${tile.resourceAmount} ${tile.improvement} continent=${tile.getContinent()}"
                    })
                    for (round in 0..100) {
                        val stop = if (round == 0) null else game.simulateUntil(round)
                        val snapshot = buildList<String> {
                            add("$stop ${game.turns} ${game.currentPlayer} ${game.victoryWinner} ${game.victoryType}")
                            for (civ in game.civilizations.sortedBy { it.civName }) {
                                val adopted = game.ruleSet.policies.keys.filter {
                                    civ.policies.isAdopted(it)
                                }.sorted()
                                add("${civ.civName} policies=$adopted research=${civ.tech.techsToResearch.toList()}")
                                add("${civ.civName} gold=${civ.gold} tech=${civ.tech.techsResearched.sorted()}")
                                for (city in civ.cities.sortedBy { it.name }) {
                                    add("${city.name} ${city.location} population=${city.population.population} production=${city.cityConstructions.currentConstructionFromQueue} buildings=${city.cityConstructions.builtBuildings.sorted()}")
                                }
                                for (unit in civ.getCivUnits().sortedBy { it.id }) {
                                    add("${unit.id} ${unit.name} ${unit.currentTile.position} movement=${unit.currentMovement} health=${unit.health} action=${unit.action}")
                                }
                            }
                            add("commands=${adapter.stamp.revision} rng=${game.decisionRandom.position}")
                        }
                        if (round < 4 || round % 10 == 0) println("M6-B fresh=$attempt round=$round ${snapshot.last()}")
                        verify("Раунд $round", snapshot)
                        if (stop == TurnStop.VICTORY) {
                            assertTrue(game.turns in (round - 1)..round)
                            assertTrue(game.victoryWinner.isNotBlank())
                            assertTrue(game.victoryType in game.gameParameters.victoryTypes)
                            break
                        }
                        if (round > 0) assertEquals(TurnStop.LIMIT, stop)
                        assertEquals(round, game.turns)
                    }
                    assertEquals("Число снимков двух прогонов", baseline.size, observed)
                }
            }
        } finally {
            Gdx.input = previousInput
        }
    }

    /** Лимит действует на все адаптеры партии, а сохранение продолжает ход после уже выполненных действий. */
    @Test(timeout = 120000)
    fun commandLimitSurvivesSaveAsTurnPhaseWithoutCarryingTheBudget() {
        val previousInput = Gdx.input
        try {
            Gdx.input = null
            CityTestFixture().use {
                val game = GameStarter.startNewGame(generatedSetup()) { }
                val adapter = com.unciv.logic.WorldCommandAdapter(game)
                val initial = adapter.stamp
                val initialPosition = game.decisionRandom.position
                val zero = com.unciv.pure.application.scenario.SimulationBudget(maxCommands = 0)
                assertEquals(TurnStop.COMMAND_LIMIT, game.simulateUntil(2, zero))
                assertEquals(initial, adapter.stamp)
                assertEquals(initialPosition, game.decisionRandom.position)
                assertFalse(game.simulateUntilWin)

                val one = com.unciv.pure.application.scenario.SimulationBudget(maxCommands = 1)
                assertEquals(TurnStop.COMMAND_LIMIT, game.simulateUntil(2, one))
                assertEquals(1L, one.accepted)
                val paused = adapter.stamp
                assertEquals(1L, paused.revision)
                assertEquals(
                    com.unciv.pure.application.scenario.TurnPhase.AFTER_ACTIONS,
                    paused.phase
                )
                assertEquals(initial.player, paused.player)
                assertEquals(initial.round, paused.round)
                assertEquals(1, game.currentPlayerCiv.cities.size)
                assertFalse(game.simulateUntilWin)
                assertEquals(TurnStop.COMMAND_LIMIT, game.simulateUntil(2, one))
                assertEquals(paused, adapter.stamp)

                val data = com.unciv.logic.UncivFiles.gameInfoToString(game.clone(), true)
                val loaded = com.unciv.logic.UncivFiles.gameInfoFromString(data)
                val resumed = com.unciv.logic.WorldCommandAdapter(loaded)
                assertEquals(paused, resumed.stamp)
                assertEquals(TurnStop.LIMIT, loaded.simulateUntil(1))
                assertTrue(resumed.stamp.revision > paused.revision)
                assertEquals(1, loaded.getCivilization(paused.player).cities.size)
                assertEquals(1, loaded.getCivilization("Greece").cities.size)
                assertEquals(TurnStop.LIMIT, game.simulateUntil(1))
                assertEquals(adapter.stamp, resumed.stamp)
                assertEquals(game.decisionRandom.position, loaded.decisionRandom.position)
                assertEquals(1L, one.accepted)
            }
        } finally {
            Gdx.input = previousInput
        }
    }

    /** Консольная серия создаёт независимые партии без наблюдателя и сохраняет исходный мир нетронутым. */
    @Test(timeout = 120000)
    fun consoleSetupRunsTwoIndependentGamesWithoutAnOpenWorld() {
        val previousInput = Gdx.input
        try {
            Gdx.input = null
            CityTestFixture().use {
                val setup = generatedSetup()
                assertEquals(42L, setup.mapParameters.seed)
                assertEquals(
                    listOf("China", "Greece"),
                    setup.gameParameters.players.map { it.chosenCiv })
                assertTrue(setup.gameParameters.players.all { it.playerType == PlayerType.AI })
                assertTrue(setup.gameParameters.victoryTypes.isNotEmpty())
                val original = GameStarter.startNewGame(setup) { }
                val initial = com.unciv.logic.WorldCommandAdapter(original).stamp
                val simulation = Simulation(original, simulationsPerThread = 2, maxTurns = 2)
                simulation.start()
                simulation.getStats()
                assertEquals(2, simulation.steps.size)
                for (step in simulation.steps) {
                    assertEquals(TurnStop.LIMIT, step.stop)
                    assertEquals(2, step.turns)
                    assertNull(step.winner)
                }
                assertEquals(initial, com.unciv.logic.WorldCommandAdapter(original).stamp)
                assertTrue(original.civilizations.all { it.cities.isEmpty() })
                assertNull(UncivGame.Current.gameInfo)
                assertNull(Gdx.input)
            }
        } finally {
            Gdx.input = previousInput
        }
    }

    /** Сверяет все 100 раундов без досрочной победы и отклоняет подмену до первой команды. */
    @Test(timeout = 180000)
    fun journalChecksEveryAcceptedCommandBeforeApplyingIt() {
        val previousInput = Gdx.input
        try {
            Gdx.input = null
            CityTestFixture().use {
                fun newWorld() = GameStarter.startNewGame(generatedSetup()) { }.apply {
                    gameParameters.victoryTypes.clear()
                }

                val runner = com.unciv.models.simulation.SimulationRunner
                val journal = runner.run(newWorld(), 100)
                assertEquals(TurnStop.LIMIT, journal.outcome.stop)
                assertEquals(100, journal.outcome.stamp.round)
                assertEquals(setOf("China", "Greece"), journal.production.map { it.owner }.toSet())
                println("M6-B replay rounds=${journal.outcome.stamp.round} commands=${journal.commands.size} production=${journal.production.size} purchases=${journal.purchases.size} battles=${journal.battles.size}")
                assertEquals(42L, journal.start.seed)
                assertTrue(journal.commands.isNotEmpty())
                assertEquals(journal.commands.size.toLong(), journal.outcome.stamp.revision)
                assertEquals(journal, runner.replay(newWorld(), journal))
                val other = newWorld()
                val wrongVersion = journal.copy(start = journal.start.copy(rulesVersion = -1))
                assertTrue(runCatching {
                    runner.replay(
                        other,
                        wrongVersion
                    )
                }.exceptionOrNull() is IllegalArgumentException)
                assertEquals(0L, other.decisionRandom.position)
                val altered = journal.copy(commands = journal.commands.toMutableList().apply {
                    this[0] = first().copy(number = 99L)
                })
                val error = runCatching { runner.replay(other, altered) }.exceptionOrNull()
                assertTrue(
                    error is IllegalStateException && error.message.orEmpty().contains("command 1")
                )
                assertEquals(0L, com.unciv.logic.WorldCommandAdapter(other).stamp.revision)
                assertTrue(other.civilizations.all { it.cities.isEmpty() })
                assertFalse(other.simulateUntilWin)
            }
        } finally {
            Gdx.input = previousInput
        }
    }

    /** Отдельная квота каждого прогона даёт одинаковые журналы и не превращает остановку в ничью. */
    @Test(timeout = 120000)
    fun seriesRecordsIndependentCommandLimitsAndRepeatableJournals() {
        CityTestFixture().use {
            val original = GameStarter.startNewGame(generatedSetup()) { }
            val simulation =
                    Simulation(original, simulationsPerThread = 2, maxTurns = 10, maxCommands = 1)
            simulation.start()
            assertEquals(2, simulation.steps.size)
            val first = requireNotNull(simulation.steps.first().journal)
            val second = requireNotNull(simulation.steps.last().journal)
            assertTrue(first !== second)
            assertEquals(first, second)
            assertEquals(1, first.commands.size)
            assertEquals(TurnStop.COMMAND_LIMIT, first.outcome.stop)
            assertEquals(0L, com.unciv.logic.WorldCommandAdapter(original).stamp.revision)
            simulation.getStats()
            val report = simulation.toString()
            assertTrue(report.contains("COMMAND_LIMIT: 2"))
            assertTrue(report.contains("completed: 0"))
            assertTrue(report.contains("Troop losses: 0"))
            assertFalse(report.contains("Draw"))
            simulation.getStats()
            assertEquals(report, simulation.toString())
        }
    }

    /** На стандартной карте с seed 42 воспроизводится и победа внутри хода до лимита. */
    @Test(timeout = 180000)
    fun defaultStrategyReplaysEarlyVictory() {
        CityTestFixture().use {
            fun newWorld() = GameStarter.startNewGame(generatedSetup()) { }
            val runner = com.unciv.models.simulation.SimulationRunner
            val game = newWorld()
            assertNull(game.aiMatchReport)
            val journal = runner.run(game, 100)
            assertEquals(TurnStop.VICTORY, journal.outcome.stop)
            assertTrue(journal.outcome.stamp.round in 0 until 100)
            assertTrue(journal.outcome.winner in setOf("China", "Greece"))
            assertEquals(game.victoryWinner, journal.outcome.winner)
            assertEquals(game.victoryType, journal.outcome.victoryType)
            assertEquals(journal, runner.replay(newWorld(), journal))
        }
    }
}
