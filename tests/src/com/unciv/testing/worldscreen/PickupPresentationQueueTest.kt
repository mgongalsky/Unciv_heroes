package com.unciv.testing.worldscreen

import com.unciv.pure.application.visitable.PickupCollected
import com.unciv.pure.domain.visitable.PickupKind
import com.unciv.ui.worldscreen.PickupPresentationQueue
import org.junit.Assert.*
import org.junit.Test

/** Проверяет локальную очередь экрана без GL, таймеров и игрового мира. */
class PickupPresentationQueueTest {
    private val gold = PickupCollected(PickupKind.Gold, 1f, 0f)
    private val food = PickupCollected(PickupKind.Food, 2f, 0f)

    /** Дублёр изображения, которое может пропасть при смене видимости. */
    private class Image : PickupPresentationQueue.Fade {
        var visible = true
        var opacity = 1f
        var removals = 0
        override fun setOpacity(alpha: Float): Boolean {
            opacity = alpha
            return visible
        }
        override fun remove() { removals++ }
    }

    /** Между двумя видимыми событиями ввод остаётся занят до конца второй анимации. */
    @Test
    fun visibleEventsPlayInOrder() {
        val shown = mutableListOf<PickupCollected>()
        val images = mutableListOf<Image>()
        val queue = PickupPresentationQueue { shown.add(it); Image().also(images::add) }
        queue.enqueue(gold)
        queue.enqueue(food)
        assertTrue(queue.busy)
        assertTrue(shown.isEmpty())
        queue.advance(0f)
        queue.advance(0.25f)
        assertEquals(listOf(gold), shown)
        assertEquals(0.75f, images.single().opacity, 0f)
        queue.advance(0.75f)
        assertEquals(listOf(gold, food), shown)
        assertEquals(1, images.first().removals)
        assertTrue(queue.busy)
        queue.advance(1f)
        assertFalse(queue.busy)
        assertEquals(1, images.last().removals)
    }

    /** Скрытая клетка и отсутствующий спрайт не требуют кадра завершения. */
    @Test
    fun skippedEventsReleaseInputImmediately() {
        val queue = PickupPresentationQueue { null }
        queue.enqueue(gold)
        queue.enqueue(food)
        queue.advance(0f)
        assertFalse(queue.busy)
    }

    /** Исчезновение изображения в середине показа освобождает ввод в том же кадре. */
    @Test
    fun visibilityLossStopsFade() {
        val image = Image()
        val queue = PickupPresentationQueue { image }
        queue.enqueue(gold)
        queue.advance(0f)
        image.visible = false
        queue.advance(0.01f)
        assertFalse(queue.busy)
        assertEquals(1, image.removals)
    }

    /** Повторная отмена безопасна, а очередь скрытого экрана не воспроизводится при возврате. */
    @Test
    fun cancellationClearsActiveAndPendingEvents() {
        val image = Image()
        val shown = mutableListOf<PickupCollected>()
        val queue = PickupPresentationQueue { shown.add(it); image }
        queue.enqueue(gold)
        queue.enqueue(food)
        queue.advance(0f)
        queue.cancel()
        queue.cancel()
        queue.advance(1f)
        assertEquals(listOf(gold), shown)
        assertEquals(1, image.removals)
        assertFalse(queue.busy)
    }
}
