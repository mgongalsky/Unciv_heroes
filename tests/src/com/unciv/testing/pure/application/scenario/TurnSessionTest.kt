package com.unciv.testing.pure.application.scenario

import com.unciv.pure.application.scenario.*
import org.junit.Assert.*
import org.junit.Test

/** Проверяет порядок игровых операций без экрана, часов и глобальных зависимостей. */
class TurnSessionTest {
    /** Записывает наблюдаемые операции двух участников и позволяет остановить ИИ на победе. */
    private class World(vararg val humans: Boolean) : TurnWorld {
        override val size get() = humans.size
        override var index = 0
        override var round = 1
        override var phase = TurnPhase.ACTIVE
        override var blocked = false
        override var victory = false
        override val manual get() = humans[index]
        var winOnAction = false
        val events = mutableListOf<String>()
        override fun begin() { events.add("begin$index") }
        override fun automate() {
            events.add("ai$index")
            if (winOnAction) victory = true
        }
        override fun finish() { events.add("end$index") }
        override fun completeRound() { events.add("round$round") }
        override fun handOver() { events.add("human$index") }
    }

    /** Первое действие завершает только текущего человека, следующего оставляет в активной фазе. */
    @Test fun hotseatHandsOverAfterAi() {
        val world = World(true, false, true)
        val session = TurnSession(world)
        val command = EndTurn(0, 1, TurnPhase.ACTIVE)
        assertEquals(TurnStop.HUMAN, session.execute(command))
        assertEquals(listOf("end0", "begin1", "ai1", "end1", "begin2", "human2"), world.events)
        assertEquals(TurnPhase.ACTIVE, world.phase)
        assertEquals(TurnStop.STALE, session.execute(command))
        assertEquals(6, world.events.size)
    }

    /** Нулевой бюджет не меняет мир, а остановка между раундами не запускает следующего участника. */
    @Test fun limitStopsBeforeNextStartAndCanResume() {
        val world = World(false).apply { phase = TurnPhase.READY }
        val session = TurnSession(world)
        assertEquals(TurnStop.LIMIT, session.runUntil(1))
        assertTrue(world.events.isEmpty())
        assertEquals(TurnStop.LIMIT, session.runUntil(2))
        assertEquals(listOf("begin0", "ai0", "end0", "round2"), world.events)
        assertEquals(TurnPhase.READY, world.phase)
        assertEquals(TurnStop.LIMIT, session.runUntil(2))
        assertEquals(4, world.events.size)
        assertEquals(TurnStop.LIMIT, session.runUntil(3))
        assertEquals(listOf("begin0", "ai0", "end0", "round3"), world.events.drop(4))
    }

    /** Уже начатый ход при передаче ИИ не получает второе начало, а победа не повторяет действия. */
    @Test fun victoryResumesAfterAutomation() {
        val world = World(false, true).apply { winOnAction = true }
        val session = TurnSession(world)
        assertEquals(TurnStop.VICTORY, session.execute(EndTurn(0, 1, world.phase)))
        assertEquals(TurnPhase.AFTER_ACTIONS, world.phase)
        assertEquals(TurnStop.VICTORY, session.execute(EndTurn(0, 1, world.phase)))
        assertEquals(listOf("ai0"), world.events)
        world.victory = false
        assertEquals(TurnStop.HUMAN, session.execute(EndTurn(0, 1, world.phase)))
        assertEquals(listOf("ai0", "end0", "begin1", "human1"), world.events)
    }

    /** Сюжетная блокировка имеет приоритет и оставляет состояние хода неизменным. */
    @Test fun pendingStoryPreventsAllEffects() {
        val world = World(true).apply { blocked = true; victory = true }
        assertEquals(TurnStop.STORY, TurnSession(world).runUntil(2))
        assertTrue(world.events.isEmpty())
        assertEquals(TurnPhase.ACTIVE, world.phase)
    }

    /** Обычная команда без доступного человека останавливается после полного обхода участников. */
    @Test fun noHumanCannotLoopForever() {
        val world = World(false, false).apply { phase = TurnPhase.READY }
        assertEquals(TurnStop.NO_HUMAN, TurnSession(world).execute(EndTurn(0, 1, world.phase)))
        assertEquals(2, world.round)
        assertEquals(0, world.index)
        assertEquals(TurnPhase.READY, world.phase)
        assertEquals(listOf("begin0", "ai0", "end0", "begin1", "ai1", "end1", "round2"), world.events)
    }
}
