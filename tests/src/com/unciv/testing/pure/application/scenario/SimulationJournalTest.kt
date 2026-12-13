package com.unciv.testing.pure.application.scenario

import com.unciv.pure.application.battle.BattleTermination
import com.unciv.pure.application.scenario.*
import org.junit.Assert.*
import org.junit.Test

/** Проверяет учёт потерь и сверку событий независимо от игрового мира. */
class SimulationJournalTest {
    private val start = SimulationStart(SimulationJournal.RULES_VERSION, "base", emptyList(), 42, 0, WorldStamp(), 5, 100, 10)
    private val outcome = SimulationOutcome(TurnStop.LIMIT, WorldStamp(round = 5), 7, null, null, emptyList())
    private val battle = SimulationBattle(2, 3, 42, "China", "Greece", 1f, 2f, BattleTermination.VICTORY, true, 4, 9)

    /** Смена стороны и прерывание боя с нейтральным гарнизоном не теряют понесённые потери. */
    @Test fun lossesFollowOriginalOwners() {
        val trace = SimulationTrace()
        trace.begin(start)
        trace.recordBattle(battle)
        trace.recordBattle(battle.copy(attacker = "Greece", defender = null, termination = null, attackerWon = null))
        val journal = trace.finish(start, outcome)
        assertEquals(mapOf("China" to 4L, "Greece" to 13L, null to 9L), journal.losses())
        assertEquals(2, journal.battles.size)
    }

    /** Повтор обнаруживает подмену числа потерь, пропущенный бой и лишнее событие. */
    @Test fun replayRejectsDifferentMissingAndExtraBattles() {
        val journal = SimulationJournal(start, emptyList(), outcome, listOf(battle))
        val trace = SimulationTrace(journal)
        trace.begin(start)
        assertTrue(runCatching { trace.recordBattle(battle.copy(attackerLosses = 0)) }.exceptionOrNull() is IllegalStateException)
        assertTrue(runCatching { trace.finish(start, outcome) }.exceptionOrNull() is IllegalStateException)
        trace.recordBattle(battle)
        assertTrue(runCatching { trace.recordBattle(battle) }.exceptionOrNull() is IllegalStateException)
        assertEquals(journal, trace.finish(start, outcome))
    }

    /** Отказ и следующая успешная покупка имеют одинаковый номер, но только одна попадает в историю мира. */
    @Test
    fun rejectedPurchaseDoesNotAdvanceReplayRevision() {
        fun run(trace: SimulationTrace, cityId: String): SimulationJournal {
            trace.begin(start)
            val command = WorldCommand(
                1, WorldStamp(player = "China", phase = TurnPhase.ACTIVE),
                WorldAction.Purchase(cityId, 2, 1, 0, "Granary", -1, "Gold", 100)
            )
            assertFalse(trace.purchase(command) { false })
            assertTrue(trace.purchase(command) { true })
            trace.record(command)
            return trace.finish(start, outcome.copy(stamp = outcome.stamp.copy(revision = 1)))
        }

        val recorded = run(SimulationTrace(), "original")
        assertEquals(1, recorded.commands.size)
        assertEquals(listOf(false, true), recorded.purchases.map { it.applied })
        assertEquals(recorded, run(SimulationTrace(recorded), "another-world"))
    }

    /** Подмена города, старого задания или момента выбора прерывает повтор до изменения очереди. */
    @Test
    fun productionChecksCityQueueAndCommandPositionBeforeAssignment() {
        val trace = SimulationTrace()
        val command = WorldCommand(
            1, WorldStamp(player = "China", phase = TurnPhase.ACTIVE),
            WorldAction.Purchase("city", 2, 1, 0, "Granary", -1, "Gold", 100)
        )
        trace.record(command)
        trace.recordProduction(2, "China", 2f, 1f, 0, "Nothing", "Granary")
        val journal = trace.finish(start, outcome)
        assertEquals(1, journal.production.single().commandsBefore)
        val replay = SimulationTrace(journal)
        replay.begin(start)
        var head = "Nothing"
        fun assign(x: Float = 2f, previous: String = head) {
            replay.recordProduction(2, "China", x, 1f, 0, previous, "Granary")
            head = "Granary"
        }
        assertTrue(runCatching { assign() }.exceptionOrNull() is IllegalStateException)
        replay.checkNext(command)
        replay.record(command)
        assertTrue(runCatching { assign(x = 3f) }.exceptionOrNull() is IllegalStateException)
        assertTrue(runCatching { assign(previous = "Library") }.exceptionOrNull() is IllegalStateException)
        assertTrue(runCatching {
            replay.finish(
                start,
                outcome
            )
        }.exceptionOrNull() is IllegalStateException)
        assertEquals("Nothing", head)
        assign()
        assertEquals("Granary", head)
        assertTrue(runCatching { assign() }.exceptionOrNull() is IllegalStateException)
        assertEquals(journal, replay.finish(start, outcome))
    }
}
