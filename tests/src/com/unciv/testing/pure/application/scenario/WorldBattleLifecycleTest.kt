package com.unciv.testing.pure.application.scenario

import com.unciv.pure.application.battle.BattleTermination
import com.unciv.pure.application.scenario.WorldBattleLifecycle
import org.junit.Assert.*
import org.junit.Test

/** Проверяет порядок эффектов одного столкновения без карты и графики. */
class WorldBattleLifecycleTest {
    private val events = mutableListOf<String>()

    private fun battle() = WorldBattleLifecycle(
        spendAttack = { events.add("attack") },
        finishArmies = { events.add("armies") },
        applyOutcome = { events.add("outcome=$it") }
    )

    /** Обе стороны могут победить. Повтор и закрытие экрана не меняют первый результат. */
    @Test
    fun victoryAppliesOnceAfterArmyCleanup() {
        for (attackerWon in listOf(true, false)) {
            events.clear()
            val battle = battle()
            assertTrue(battle.finish(BattleTermination.VICTORY, attackerWon))
            assertFalse(battle.finish(BattleTermination.VICTORY, !attackerWon))
            battle.consumeWorldAttack()
            assertEquals(listOf("attack", "armies", "outcome=$attackerWon"), events)
        }
    }

    /** Предварительная оплата не мешает последующему применению взаимного уничтожения. */
    @Test
    fun mutualDefeatAfterEarlyPayment() {
        val battle = battle()
        battle.consumeWorldAttack()
        battle.consumeWorldAttack()
        assertEquals(listOf("attack"), events)
        assertTrue(battle.finish(BattleTermination.MUTUAL_DEFEAT, null))
        assertEquals(listOf("attack", "armies", "outcome=null"), events)
    }

    /** Лимит, отсутствие прогресса и потеря активного отряда не означают гибель обеих сторон. */
    @Test
    fun technicalStopsDoNotApplyWorldOutcome() {
        for (reason in listOf(BattleTermination.MAX_TURNS, BattleTermination.STALEMATE, BattleTermination.NO_CURRENT_TROOP)) {
            events.clear()
            val battle = battle()
            assertTrue(battle.finish(reason, null))
            assertFalse(battle.finish(BattleTermination.MUTUAL_DEFEAT, null))
            assertEquals(listOf("attack", "armies"), events)
        }
    }

    /** Противоречивые данные отклоняются до оплаты, корректный результат всё ещё можно принять. */
    @Test
    fun invalidOutcomeDoesNotConsumeBattle() {
        val battle = battle()
        for (reason in BattleTermination.values()) {
            val invalidWinner = if (reason == BattleTermination.VICTORY) null else true
            val failure = runCatching { battle.finish(reason, invalidWinner) }.exceptionOrNull()
            assertTrue(failure is IllegalArgumentException)
        }
        assertTrue(events.isEmpty())
        assertTrue(battle.finish(BattleTermination.VICTORY, true))
        assertEquals(listOf("attack", "armies", "outcome=true"), events)
    }

    /** Обработчик списания атаки не может вложенным вызовом изменить исход или порядок эффектов. */
    @Test
    fun nestedCompletionCannotReplaceVictory() {
        lateinit var battle: WorldBattleLifecycle
        battle = WorldBattleLifecycle(
            spendAttack = {
                events.add("attack")
                assertFalse(battle.finish(BattleTermination.VICTORY, false))
            },
            finishArmies = { events.add("armies") },
            applyOutcome = { events.add("outcome=$it") }
        )
        assertTrue(battle.finish(BattleTermination.VICTORY, true))
        assertEquals(listOf("attack", "armies", "outcome=true"), events)
    }

    /** После досрочного выхода позднее событие победы не меняет владельца цели. */
    @Test
    fun interruptedBattleCannotApplyLateVictory() {
        val battle = battle()
        assertTrue(battle.interrupt())
        assertFalse(battle.interrupt())
        assertFalse(battle.finish(BattleTermination.VICTORY, true))
        assertEquals(listOf("attack", "armies"), events)
    }
}
