package com.unciv.ui.worldscreen

import com.unciv.pure.application.visitable.PickupCollected
import java.util.concurrent.ConcurrentLinkedQueue

/** Очередь одного экрана. Из фонового потока допустима только передача неизменяемого события. */
class PickupPresentationQueue(private val show: (PickupCollected) -> Fade?) {
    /** Один эффект может одновременно обслуживать несколько изображений одной клетки. */
    interface Fade {
        /** Возвращает false, когда изображение исчезло или стало невидимым. */
        fun setOpacity(alpha: Float): Boolean
        fun remove()
    }

    private val pending = ConcurrentLinkedQueue<PickupCollected>()
    private var active: Fade? = null
    private var elapsed = 0f
    val busy: Boolean get() = active != null || pending.isNotEmpty()

    fun enqueue(event: PickupCollected) {
        pending.add(event)
    }

    /** Время задаёт экран. Скрытые события не задерживают следующие видимые объекты. */
    fun advance(delta: Float) {
        val current = active
        if (current != null) {
            elapsed += delta.coerceAtLeast(0f)
            if (elapsed < 1f && current.setOpacity(1f - elapsed)) return
            active = null
            current.remove()
        }
        while (active == null) {
            val event = pending.poll() ?: return
            active = show(event)
            elapsed = 0f
        }
    }

    /** Смена экрана отменяет только показ, все награды уже применены. */
    fun cancel() {
        pending.clear()
        val current = active
        active = null
        current?.remove()
    }
}
