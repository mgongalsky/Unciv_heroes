package com.unciv.testing.characterization.scenario

import com.badlogic.gdx.math.Vector2
import com.unciv.logic.GameInfo
import com.unciv.logic.UncivFiles
import com.unciv.logic.civilization.CivilizationInfo
import com.unciv.logic.civilization.PlayerType
import com.unciv.testing.city.CityTestFixture
import org.junit.Assert.*
import org.junit.Test
import com.badlogic.gdx.Gdx

/** Наблюдает передачу хода на настоящей модели мира без запуска WorldScreen. */
class TurnFlowTest {
    /** Ход мира не требует устройства ввода даже при первом обращении к действиям юнита. */
    private fun withWorld(run: (CityTestFixture) -> Unit) {
        val previousInput = Gdx.input
        val previousWorld = CivilizationInfo.monsterGameInfo
        try {
            Gdx.input = null
            CivilizationInfo.monsterGameInfo = GameInfo()
            CityTestFixture().use(run)
        } finally {
            CivilizationInfo.monsterGameInfo = previousWorld
            Gdx.input = previousInput
        }
    }

    private fun hotseat(fixture: CityTestFixture): GameInfo {
        fixture.foundCity()
        val game = fixture.game.clone()
        game.turns = 1
        game.civilizations.add(CivilizationInfo("Greece").apply {
            playerType = PlayerType.Human
            tech.techsResearched.addAll(game.civilizations.first().tech.techsResearched)
        })
        game.setTransients()
        game.currentPlayerCiv.addGold(100)
        val warrior = requireNotNull(game.currentPlayerCiv.placeUnitNearTile(Vector2(2f, 0f), "Warrior"))
        warrior.currentMovement = 0.75f
        return game
    }

    /** Как в WorldScreen, выполняем переход на подготовленной копии, сохраняя исходный мир. */
    private fun advance(source: GameInfo) = source.clone().apply {
        setTransients()
        nextTurn()
    }

    /** Расходы на войска входят в итоговую сумму один раз и относятся к завершившему ход игроку. */
    @Test fun outgoingPlayerPaysUpkeepOnceOnCopy() = withWorld { fixture ->
        val source = hotseat(fixture)
        val rome = source.currentPlayerCiv
        repeat(16) { requireNotNull(rome.placeUnitNearTile(Vector2(1f, 1f), "Warrior")) }
        rome.updateStatsForNextTurn()
        val upkeep = rome.stats().getStatMapForNextTurn().getValue("Unit upkeep").gold
        val net = rome.statsForNextTurn.gold.toInt()
        val culture = rome.statsForNextTurn.culture.toInt()
        val gold = rome.gold
        val previousCulture = rome.totalCultureForContests
        val greekGold = source.getCivilization("Greece").gold
        assertTrue("Содержание должно быть платным, получено $upkeep", upkeep < 0f)
        assertTrue("Итоговый доход должен отличаться от нуля", net != 0)
        val next = advance(source)
        assertEquals("Greece", next.currentPlayer)
        assertEquals(1, next.turns)
        assertEquals(gold + net, next.getCivilization("Rome").gold)
        assertEquals(previousCulture + culture, next.getCivilization("Rome").totalCultureForContests)
        assertEquals(greekGold, next.currentPlayerCiv.gold)
        assertEquals("Rome", source.currentPlayer)
        assertEquals(gold, rome.gold)
        assertEquals(previousCulture, rome.totalCultureForContests)
    }

    /** Загрузка между ходами людей не повторяет начисления и не возвращает движение досрочно. */
    @Test fun reloadBetweenPlayersPreservesSpentMovementUntilRoundWraps() = withWorld { fixture ->
        val original = hotseat(fixture)
        val between = advance(original)
        val rome = between.getCivilization("Rome")
        assertEquals("Greece", between.currentPlayer)
        assertEquals(0.75f, rome.getCivUnits().single().currentMovement, 0f)
        val saved = UncivFiles.gameInfoToString(between.clone(), true)
        val loaded = UncivFiles.gameInfoFromString(saved)
        assertEquals("Greece", loaded.currentPlayer)
        assertEquals(1, loaded.turns)
        val restored = loaded.getCivilization("Rome")
        assertEquals(rome.gold, restored.gold)
        assertEquals(rome.totalCultureForContests, restored.totalCultureForContests)
        assertEquals(0.75f, restored.getCivUnits().single().currentMovement, 0f)
        val next = advance(loaded)
        assertEquals("Rome", next.currentPlayer)
        assertEquals(2, next.turns)
        assertEquals(rome.gold, next.currentPlayerCiv.gold)
        val unit = next.currentPlayerCiv.getCivUnits().single()
        assertEquals(unit.getMaxMovement().toFloat(), unit.currentMovement, 0f)
        assertEquals(0.75f, restored.getCivUnits().single().currentMovement, 0f)
    }

    /** Загруженная победа блокирует повторную передачу хода до явного продолжения игры. */
    @Test
    fun savedVictoryStopsTransfersUntilContinuation() = withWorld { fixture ->
        val source = hotseat(fixture)
        assertTrue(source.recordVictory("Rome", "CaptureCity"))
        val stopped =
                UncivFiles.gameInfoFromString(UncivFiles.gameInfoToString(source.clone(), false))
        val rome = stopped.currentPlayerCiv
        assertEquals("Rome", stopped.victoryWinner)
        assertTrue(stopped.shouldStopForVictory)
        val gold = rome.gold
        val culture = rome.totalCultureForContests
        repeat(2) {
            stopped.nextTurn()
            assertSame(rome, stopped.currentPlayerCiv)
            assertEquals(1, stopped.turns)
            assertEquals(gold, rome.gold)
            assertEquals(culture, rome.totalCultureForContests)
            assertEquals(0.75f, rome.getCivUnits().single().currentMovement, 0f)
        }
        stopped.oneMoreTurnMode = true
        val continued = advance(stopped)
        assertEquals("Greece", continued.currentPlayer)
        assertEquals(1, continued.turns)
        assertEquals("Rome", continued.victoryWinner)
        assertFalse(continued.shouldStopForVictory)
        assertEquals(
            0.75f,
            continued.getCivilization("Rome").getCivUnits().single().currentMovement,
            0f
        )
    }

    /** Цепочка выбывших ИИ возвращает управление на лимите после единственной нейтральной фазы. */
    @Test(timeout = 30000)
    fun allAiLoopStopsAtSimulationLimit() = withWorld { fixture ->
        val game = fixture.game.clone()
        game.turns = 1
        game.civilizations.single().playerType = PlayerType.AI
        game.setTransients()
        assertTrue(game.currentPlayerCiv.isDefeated())
        assertEquals(PlayerType.AI, game.currentPlayerCiv.playerType)
        game.simulateMaxTurns = 2
        game.simulateUntilWin = true
        val rounds = mutableListOf<Int>()
        val city = object : com.unciv.logic.city.CityInfo() {
            override fun completeNeutralRound() {
                rounds.add(game.turns)
                check(rounds.size == 1) { "Повторная нейтральная фаза за пределом симуляции" }
                super.completeNeutralRound()
            }
        }.apply {
            state.ownership = com.unciv.pure.domain.city.CityOwnership.Neutral
            state.garrison = com.unciv.pure.domain.army.Army(2)
            location = Vector2(4f, 0f)
            tiles.add(location)
            bindNeutralWorld(game)
        }
        game.cityRegistry.register(city)
        city.setTransients()
        val limit = com.unciv.pure.application.scenario.TurnStop.LIMIT
        assertEquals(limit, game.nextTurn())
        assertFalse(game.simulateUntilWin)
        assertEquals(limit, game.simulateUntil(2))
        assertEquals(listOf(2), rounds)
        assertEquals(2, game.turns)
        assertFalse(game.shouldStopForVictory)
    }

    /** При продолжении сохранённого хода ИИ счётчик начала хода не уменьшается второй раз. */
    @Test
    fun resumedAiTurnSkipsOnlyTheAlreadyStartedPhase() = withWorld { fixture ->
        val source = hotseat(fixture)
        // У Греции нет войск и городов. Это исключает выбор действий ИИ, сохраняя передачу хода.
        val ai = source.getCivilization("Greece")
        ai.playerType = PlayerType.AI
        assertTrue(ai.isDefeated())
        ai.addFlag("TurnsTillNextDiplomaticVote", 5)
        val normal = advance(source)
        assertEquals("Rome", normal.currentPlayer)
        assertEquals(2, normal.turns)
        assertEquals(4, normal.getCivilization("Greece").getTurnsTillNextDiplomaticVote())

        source.currentPlayer = ai.civName
        source.currentPlayerCiv = ai
        ai.startTurn()
        assertEquals(4, ai.getTurnsTillNextDiplomaticVote())
        assertTrue(source.recordVictory(ai.civName, "CaptureCity"))
        val paused =
                UncivFiles.gameInfoFromString(UncivFiles.gameInfoToString(source.clone(), true))
        assertEquals("Greece", paused.currentPlayer)
        assertTrue(paused.shouldStopForVictory)
        paused.oneMoreTurnMode = true
        val resumed = advance(paused)
        assertEquals("Rome", resumed.currentPlayer)
        assertEquals(2, resumed.turns)
        assertEquals("Greece", resumed.victoryWinner)
        assertEquals(4, resumed.getCivilization("Greece").getTurnsTillNextDiplomaticVote())
        val following = advance(resumed)
        assertEquals(3, following.turns)
        assertEquals(3, following.getCivilization("Greece").getTurnsTillNextDiplomaticVote())
    }

    /** Отчёт различает паузу и победу, даже когда победитель не совпадает с активным участником. */
    @Test
    fun simulationReportsRecordedWinnerAndDoesNotReevaluateOnLimit() = withWorld { fixture ->
        val game = hotseat(fixture)
        val limit = com.unciv.models.simulation.SimulationStep(game, game.simulateUntil(game.turns))
        assertEquals(com.unciv.pure.application.scenario.TurnStop.LIMIT, limit.stop)
        assertNull(limit.winner)
        assertNull(limit.victoryType)
        assertTrue(game.recordVictory("Greece", "CaptureCity"))
        val result =
                com.unciv.models.simulation.SimulationStep(game, game.simulateUntil(game.turns))
        assertEquals(com.unciv.pure.application.scenario.TurnStop.VICTORY, result.stop)
        assertEquals("Greece", result.winner)
        assertEquals("CaptureCity", result.victoryType)
        assertEquals("Rome", result.currentPlayer)
        assertNull(limit.winner)
    }

    /** Команда от исходного экрана применима к копии только до смены игрока или раунда. */
    @Test
    fun repeatedScreenCommandCannotAdvanceAnotherTurn() = withWorld { fixture ->
        val source = hotseat(fixture)
        val command = source.endTurnCommand()
        val game = source.clone().apply { setTransients() }
        assertEquals(com.unciv.pure.application.scenario.TurnStop.HUMAN, game.nextTurn(command))
        val greekGold = game.currentPlayerCiv.gold
        assertEquals(com.unciv.pure.application.scenario.TurnStop.STALE, game.nextTurn(command))
        assertEquals("Greece", game.currentPlayer)
        assertEquals(greekGold, game.currentPlayerCiv.gold)
        game.nextTurn()
        assertEquals("Rome", game.currentPlayer)
        assertEquals(com.unciv.pure.application.scenario.TurnStop.STALE, game.nextTurn(command))
        assertEquals(2, game.turns)
        assertEquals("Rome", game.currentPlayer)
    }

    /** Снимок после действий ИИ продолжает завершение хода без повторного начала и автоматизации. */
    @Test
    fun savedAfterActionsFinishesWithoutAnotherStart() = withWorld { fixture ->
        val source = hotseat(fixture)
        val rome = source.currentPlayerCiv
        rome.playerType = PlayerType.AI
        rome.addFlag("TurnsTillNextDiplomaticVote", 4)
        source.turnPhase = com.unciv.pure.application.scenario.TurnPhase.AFTER_ACTIONS
        assertTrue(source.recordVictory("Rome", "CaptureCity"))
        val loaded =
                UncivFiles.gameInfoFromString(UncivFiles.gameInfoToString(source.clone(), false))
        assertEquals(source.turnPhase, loaded.turnPhase)
        loaded.oneMoreTurnMode = true
        val next = advance(loaded)
        assertEquals("Greece", next.currentPlayer)
        val previous = next.getCivilization("Rome")
        assertEquals(4, previous.getTurnsTillNextDiplomaticVote())
        assertEquals(0.75f, previous.getCivUnits().single().currentMovement, 0f)
    }
}
