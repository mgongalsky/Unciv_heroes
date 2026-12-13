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
import com.badlogic.gdx.backends.headless.mock.input.MockInput

/** Наблюдает передачу хода на настоящей модели мира без запуска WorldScreen. */
class TurnFlowTest {
    /** Даже завершение хода без экрана инициализирует клавиши UnitActionType через Gdx.input. */
    private fun withWorld(run: (CityTestFixture) -> Unit) {
        val previousInput = Gdx.input
        val previousWorld = CivilizationInfo.monsterGameInfo
        try {
            Gdx.input = MockInput()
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

    /** Фиксирует обход лимита в старом цикле ИИ. При переносе M3-B ожидается штатная остановка на лимите. */
    @Test(timeout = 30000)
    fun allAiLoopCrossesSimulationLimit() = withWorld { fixture ->
        val game = fixture.game.clone()
        game.turns = 1
        game.civilizations.single().playerType = PlayerType.AI
        game.setTransients()
        // Выбывший участник исключает случайные решения ИИ и победу, но цикл продолжает передавать ход.
        assertTrue(game.currentPlayerCiv.isDefeated())
        assertEquals(PlayerType.AI, game.currentPlayerCiv.playerType)
        game.simulateMaxTurns = 2
        game.simulateUntilWin = true
        val rounds = mutableListOf<Int>()
        val stop = IllegalStateException("Остановлено тестом после превышения лимита")
        val city = object : com.unciv.logic.city.CityInfo() {
            override fun completeNeutralRound() {
                rounds.add(game.turns)
                // Синхронно выходим из nextTurn даже при неизменном номере раунда.
                if (rounds.size >= 2) throw stop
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
        try {
            game.nextTurn()
            fail("Изменился контракт остановки цепочки ИИ на раунде ${game.turns}")
        } catch (failure: IllegalStateException) {
            if (failure !== stop) throw failure
        }
        assertEquals(listOf(2, 3), rounds)
        assertEquals(game.simulateMaxTurns + 1, game.turns)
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
}
