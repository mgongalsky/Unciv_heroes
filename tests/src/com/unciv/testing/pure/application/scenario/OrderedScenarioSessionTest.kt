package com.unciv.testing.pure.application.scenario

import com.unciv.pure.application.scenario.OrderedScenarioSession
import com.unciv.pure.application.scenario.ScenarioSessionEngine
import com.unciv.scenario.protocol.*
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors

/** Проверяет упорядочивание запросов без движка, сети и глобального состояния игры. */
class OrderedScenarioSessionTest {
    /** Передача хода меняет сторону, обычное игровое действие может быть отклонено. */
    private class Engine : ScenarioSessionEngine {
        override var activePlayer = "Rome"
        var calls = 0
        override fun execute(player: String, action: ScenarioAction): Boolean {
            calls++
            if (action != ScenarioAction.EndTurn) return false
            activePlayer = if (player == "Rome") "Greece" else "Rome"
            return true
        }
    }

    private val engine = Engine()
    private val session = OrderedScenarioSession(engine)
    private val first = ScenarioRequest(ScenarioProtocol.VERSION, 1, 0, ScenarioAction.EndTurn)

    /** Повтор после передачи хода возвращает прежнюю квитанцию при более новой ревизии партии. */
    @Test fun retryAfterAnotherPlayerMovedDoesNotEndAnotherTurn() {
        val reply = session.submit("Rome", first)
        assertEquals(ScenarioReply(1, 1), reply)
        assertEquals(ScenarioCursor(1, null), session.cursor("Greece"))
        assertEquals(ScenarioReply(1, 2), session.submit("Greece", first.copy(expectedRevision = 1)))
        assertEquals(reply, session.submit("Rome", first))
        assertEquals(ScenarioCursor(2, reply), session.cursor("Rome"))
        assertEquals(2, engine.calls)
    }

    /** Ошибка версии, неверный номер и запрос наблюдателя не занимают место в очереди. */
    @Test fun malformedEnvelopesAndSpectatorsCannotAdvance() {
        assertEquals(ScenarioRejection.VERSION, session.submit("Rome", first.copy(version = 0)).rejection)
        for (number in listOf(0L, -1L, Long.MAX_VALUE))
            assertEquals(ScenarioRejection.INVALID_SEQUENCE, session.submit("Rome", first.copy(sequence = number)).rejection)
        assertEquals(ScenarioRejection.OUT_OF_ORDER, session.submit("Rome", first.copy(sequence = 2)).rejection)
        assertEquals(ScenarioRejection.SPECTATOR, session.submit(null, first).rejection)
        assertEquals(ScenarioCursor(0, null), session.cursor(null))
        assertEquals(ScenarioCursor(0, null), session.cursor("Rome"))
        assertEquals(0, engine.calls)
    }

    /** Изменённый запрос под занятым номером не заменяет ответ, давно обработанный номер не исполняется. */
    @Test fun conflictAndOldSequenceCannotReplaceReceipt() {
        val reply = session.submit("Rome", first)
        assertEquals(ScenarioRejection.CONFLICT, session.submit("Rome", first.copy(action = ScenarioAction.Visit(1))).rejection)
        assertEquals(reply, session.cursor("Rome").lastReply)
        assertEquals(ScenarioRejection.NOT_YOUR_TURN, session.submit("Rome", first.copy(sequence = 2, expectedRevision = 1)).rejection)
        assertEquals(ScenarioRejection.OUT_OF_ORDER, session.submit("Rome", first).rejection)
        assertEquals(1, engine.calls)
    }

    /** Отказы расходуют номер участника, сохраняя ревизию и результат точного повтора. */
    @Test fun rejectedActionsDoNotAdvanceWorldRevision() {
        assertEquals(ScenarioRejection.STALE, session.submit("Rome", first.copy(expectedRevision = 4)).rejection)
        val invalid = first.copy(sequence = 2, action = ScenarioAction.Visit(5))
        val reply = session.submit("Rome", invalid)
        assertEquals(ScenarioReply(2, 0, ScenarioRejection.INVALID_ACTION), reply)
        assertEquals(reply, session.submit("Rome", invalid))
        assertEquals(1, engine.calls)
        assertEquals(ScenarioReply(3, 1), session.submit("Rome", first.copy(sequence = 3)))
    }

    /** Две доставки одного намерения одновременно приводят к единственному вызову исполнителя. */
    @Test(timeout = 10000) fun concurrentRetriesApplyOnlyOnce() {
        val pool = Executors.newFixedThreadPool(2)
        try {
            val ready = CountDownLatch(2)
            val replies = List(2) {
                pool.submit<ScenarioReply> {
                    ready.countDown()
                    ready.await()
                    session.submit("Rome", first)
                }
            }.map { it.get() }
            assertEquals(listOf(ScenarioReply(1, 1), ScenarioReply(1, 1)), replies)
            assertEquals(1, engine.calls)
        } finally {
            pool.shutdownNow()
        }
    }
}
