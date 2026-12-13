package com.unciv.testing.worldscreen

import com.unciv.ui.worldscreen.MovementRequests
import org.junit.Assert.*
import org.junit.Test

/** Проверяет запоздавшие ответы расчёта пути без запуска потоков и графики. */
class MovementRequestsTest {
    private val requests = MovementRequests()
    private val state = MovementRequests.State(1, "Rome", 7, 1f, 2f, 3f, null)

    /** Повторный ввод не начинает параллельный расчёт, а результат можно применить один раз. */
    @Test
    fun onlyOneActiveCalculationCanFinishOnce() {
        val first = requireNotNull(requests.begin(state))
        assertNull(requests.begin(state))
        assertTrue(requests.finish(first, state))
        assertFalse(requests.finish(first, state))
        assertFalse(requests.pending)
    }

    /** При смене хода, игрока или состояния героя ответ отбрасывается с освобождением ввода. */
    @Test
    fun changedStateOrLostPermissionDiscardsResult() {
        for (current in listOf(null, state.copy(turn = 2), state.copy(player = "Greece"),
            state.copy(heroId = 8), state.copy(x = 0f), state.copy(y = 0f),
            state.copy(movement = 2f), state.copy(action = "Explore"))) {
            val request = requireNotNull(requests.begin(state))
            assertFalse(requests.finish(request, current))
            assertFalse(requests.pending)
        }
    }

    /** После возврата на экран прежний ответ не мешает повторной команде с теми же данными. */
    @Test
    fun cancelledRequestCannotConsumeItsReplacement() {
        val old = requireNotNull(requests.begin(state))
        requests.cancel()
        val fresh = requireNotNull(requests.begin(state))
        assertFalse(requests.finish(old, state))
        assertTrue(requests.pending)
        assertTrue(requests.finish(fresh, state))
    }

    /** Старое нажатие не может применить маршрут после смены цели, начала движения или закрытия экрана. */
    @Test
    fun onlyLatestPreviewCanStartMovement() {
        val old = requests.beginPreview()
        val fresh = requests.beginPreview()
        assertFalse(requests.finishPreview(old))
        assertTrue(requests.finishPreview(fresh))
        assertFalse(requests.finishPreview(fresh))
        val beforeMove = requests.beginPreview()
        val move = requireNotNull(requests.begin(state))
        assertFalse(requests.finishPreview(beforeMove))
        assertTrue(requests.finish(move, state))
        val beforeClose = requests.beginPreview()
        requests.cancel()
        assertFalse(requests.finishPreview(beforeClose))
    }
}
